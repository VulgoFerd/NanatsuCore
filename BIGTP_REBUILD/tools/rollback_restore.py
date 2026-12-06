"""Devolve o excesso de TP guardado pelo rollback_prepare.py — versao transacional.

Rode este script depois de reinstalar os tres JARs do BigTP e antes de qualquer
jogador entrar. A primeira leitura do BigTP migra o espelho para a autoridade, e o
excesso precisa estar somado antes disso.

Guardas:
  - Exige estado compativel com a preparacao (NBT sem autoridade LONG).
  - Recusa autoridade LONG ja existente, salvo se for a mesma transacao ja concluida.
  - Vincula a restauracao ao txid original do prepare.
  - Exige jrmcTpint (TAG_INT) valido e nao-negativo; ausencia/tipo invalido/negativo
    marcam SUSPECT e recusam sem tocar no NBT.

Uso:
    python BIGTP_REBUILD/tools/rollback_restore.py --world <servidor> [--dry-run] [--diff] [--atomic]
"""
import argparse
import datetime
import os
import sys
import uuid

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_journal as jn
import bigtp_nbt as nbt

INT_MAX = nbt.INT_MAX
LONG_MAX = nbt.LONG_MAX


def _mark_restore_suspect(world_arg, name, reason, txid_prepare, prep_entry, ledger_path, ledger):
    try:
        txid = str(uuid.uuid4())
        jentry = {
            "txid": txid,
            "op": "restore",
            "file": name,
            "state": "SUSPECT",
            "txid_prepare": txid_prepare,
            "reason": reason,
            "created_at": datetime.datetime.now().isoformat(timespec="seconds"),
        }
        jn.write_journal(world_arg, jentry)
    except Exception:
        pass
    try:
        if ledger is not None and isinstance(ledger, dict) and name in (ledger.get("files") or {}):
            if prep_entry is not None:
                prep_entry = dict(prep_entry)
                prep_entry["state"] = "SUSPECT"
                ledger["files"][name] = prep_entry
            else:
                ledger["files"][name]["state"] = "SUSPECT"
            jn.save_ledger(ledger_path, ledger)
    except Exception:
        pass


def _find_prepare_entry(ledger, name):
    entry = ledger["files"].get(name)
    if not entry:
        return None
    if not entry.get("prepared"):
        return None
    return entry


def restore_world(world_arg, dry_run=False, diff=False, atomic=False):
    data_dir = jn.playerdata_dir(world_arg)
    broot = jn.backup_root(world_arg)
    ledger_path = os.path.join(broot, jn.LEDGER_NAME)
    if not os.path.isfile(ledger_path):
        raise jn.RollbackError("ledger nao encontrado em %s (rode rollback_prepare.py antes)" % ledger_path)

    try:
        jn.schema_probe(world_arg)
    except Exception:
        pass

    if dry_run:
        pendings = [j for j in jn.list_journals(world_arg) if j.get("state") != "COMMITTED"]
        if pendings:
            print("dry-run: transacao pendente detectada (txid=%s, estado=%s); "
                  "execute sem --dry-run para recuperar"
                  % (pendings[0].get("txid"), pendings[0].get("state")))
            return
        ledger = jn.load_ledger(ledger_path)
        restored = 0
        for name, entry in sorted(ledger["files"].items()):
            path = os.path.join(data_dir, name)
            if not os.path.isfile(path):
                print("skip  %-40s playerdata ausente" % name)
                continue
            prep_entry = _find_prepare_entry(ledger, name)
            if prep_entry is None:
                print("skip  %-40s sem preparacao registrada" % name)
                continue
            if prep_entry.get("restored"):
                print("keep  %-40s ja restaurado em %s [dry-run]" % (name, prep_entry.get("restored_at")))
                continue
            excess = int(prep_entry.get("excess") or 0)
            root_name, root_node = nbt.load(path)
            persisted = nbt.player_persisted(root_node)
            authority, mirror = nbt.read_tp(persisted) if persisted is not None else (None, None)
            mirror_node = persisted.get("jrmcTpint") if isinstance(persisted, dict) else None
            mirror_type_ok = (mirror_node is not None and mirror_node[0] == nbt.TAG_INT)
            if authority is None and (not mirror_type_ok or mirror is None or mirror < 0):
                print("suspect %-38s espelho INT (jrmcTpint) ausente/invalido/negativo [dry-run]" % name)
                continue
            base = authority if authority is not None else mirror
            new_balance = base + excess
            if new_balance > LONG_MAX:
                new_balance = LONG_MAX
            print("restore %-38s %d + %d = %d [dry-run]" % (name, base, excess, new_balance))
            if diff:
                print("     diff: jrmcTpL: %s -> %s" % (authority, new_balance))
                print("     diff: jrmcTpint: %s -> %s" % (mirror, min(new_balance, INT_MAX)))
            restored += 1
        print("\n%d arquivo(s) avaliado(s) | nenhum arquivo alterado (dry-run)" % restored)
        return

    lock = jn.acquire_lock(world_arg)
    try:
        jn.migrate_old_ledger(world_arg)
        jn.recover_pending(world_arg)
        ledger = jn.load_ledger(ledger_path)

        restored = 0
        touched_names = []
        touched_base = {}
        try:
            for name, entry in sorted(ledger["files"].items()):
                path = os.path.join(data_dir, name)
                if not os.path.isfile(path):
                    print("skip  %-40s playerdata ausente" % name)
                    continue

                prep_entry = _find_prepare_entry(ledger, name)
                if (ledger["files"].get(name) or {}).get("state") == "SUSPECT":
                    raise jn.InconsistentState("transacao SUSPECT para %s; resolucao manual necessaria" % name)
                if prep_entry is None:
                    print("skip  %-40s sem preparacao registrada" % name)
                    continue

                if prep_entry.get("restored"):
                    print("keep  %-40s ja restaurado em %s" % (name, prep_entry.get("restored_at")))
                    continue

                touched_names.append(name)
                excess = int(prep_entry.get("excess") or 0)
                txid_prepare = prep_entry.get("txid")

                root_name, root_node = nbt.load(path)
                persisted = nbt.player_persisted(root_node)
                if persisted is None:
                    raise jn.RollbackError("sem ForgeData/PlayerPersisted em %s" % name)
                authority, mirror = nbt.read_tp(persisted)

                aborted_restore = any(j.get("state") == "ABORTED" and j.get("op") == "restore"
                                     and j.get("file") == name for j in jn.list_journals(world_arg))
                if aborted_restore and authority is not None:
                    persisted["jrmcTpint"] = (nbt.TAG_INT, int(prep_entry.get("mirror_after") or INT_MAX))
                    persisted.pop("jrmcTpL", None)
                    persisted.pop("jrmcTplong", None)
                    nbt.atomic_save(path, root_name, root_node)
                    root_name, root_node = nbt.load(path)
                    persisted = nbt.player_persisted(root_node)
                    authority, mirror = nbt.read_tp(persisted)

                mirror_node = persisted.get("jrmcTpint") if isinstance(persisted, dict) else None
                mirror_type_ok = (mirror_node is not None and mirror_node[0] == nbt.TAG_INT)
                if authority is None and (not mirror_type_ok or mirror is None or mirror < 0):
                    reason = ("espelho INT (jrmcTpint) ausente, tipo NBT invalido ou negativo "
                              "em %s (node=%r, mirror=%r)" % (name, mirror_node, mirror))
                    _mark_restore_suspect(world_arg, name, reason, txid_prepare, prep_entry,
                                         ledger_path, ledger)
                    raise jn.SuspectState(reason)

                balance_after_expected = None
                base = authority if authority is not None else mirror
                touched_base[name] = base
                balance_after_expected = base + excess
                if balance_after_expected > LONG_MAX:
                    balance_after_expected = LONG_MAX

                if authority is not None:
                    if authority == balance_after_expected and prep_entry.get("restored"):
                        print("keep  %-40s ja restaurado" % name)
                        continue
                    raise jn.InconsistentState(
                        "autoridade LONG ja existente em %s (authority=%d); "
                        "restauracao recusada para evitar duplicacao" % (name, authority))

                if not txid_prepare:
                    raise jn.InconsistentState("prepare sem txid em %s" % name)

                txid = str(uuid.uuid4())
                jentry = {
                    "txid": txid,
                    "op": "restore",
                    "file": name,
                    "state": "PREPARED",
                    "txid_prepare": txid_prepare,
                    "excess": excess,
                    "balance_before": base,
                    "balance_after": balance_after_expected,
                    "created_at": datetime.datetime.now().isoformat(timespec="seconds"),
                    "hashes": {
                        "before": jn.sha256_file(path),
                    },
                }

                jn.write_journal(world_arg, jentry)
                jn._maybe_fault("after_journal_prepared")

                new_balance = base + excess
                if new_balance > LONG_MAX:
                    new_balance = LONG_MAX
                persisted["jrmcTpL"] = (nbt.TAG_LONG, new_balance)
                persisted["jrmcTpint"] = (nbt.TAG_INT, min(new_balance, INT_MAX))
                nbt.atomic_save(path, root_name, root_node)
                jn._maybe_fault("after_nbt_write")

                rn2, rn2node = nbt.load(path)
                p2 = nbt.player_persisted(rn2node)
                a2, m2 = nbt.read_tp(p2) if p2 is not None else (None, None)
                if a2 != new_balance:
                    try:
                        persisted["jrmcTpint"] = (nbt.TAG_INT, int(prep_entry.get("mirror_after") or INT_MAX))
                        persisted.pop("jrmcTpL", None)
                        persisted.pop("jrmcTplong", None)
                        nbt.atomic_save(path, root_name, root_node)
                    except Exception:
                        pass
                    jentry["state"] = "ABORTED"
                    jentry["reason"] = "verificacao pos-escrita falhou (authority=%r)" % (a2,)
                    jn.write_journal(world_arg, jentry)
                    raise jn.RollbackError("verificacao pos-escrita falhou para %s" % name)
                modified_hash = jn.sha256_file(path)
                jn._maybe_fault("after_nbt_verify")

                prep_entry["restored"] = True
                prep_entry["restored_at"] = datetime.datetime.now().isoformat(timespec="seconds")
                prep_entry["state"] = "COMMITTED"
                prep_entry["txid_restore"] = txid
                prep_entry["balance_before_restore"] = base
                prep_entry["balance_after"] = new_balance
                prep_entry.setdefault("hashes", {})["restored"] = modified_hash
                ledger["files"][name] = prep_entry
                jn.save_ledger(ledger_path, ledger)
                jn._maybe_fault("after_ledger_commit")

                jentry["state"] = "COMMITTED"
                jentry["balance_after"] = new_balance
                jentry["hashes"]["modified"] = modified_hash
                jentry["committed_at"] = datetime.datetime.now().isoformat(timespec="seconds")
                jn.write_journal(world_arg, jentry)

                restored += 1
                if diff:
                    print("     diff: jrmcTpL: %s -> %s" % (base, new_balance))
                    print("     diff: jrmcTpint: %s -> %s" % (mirror, min(new_balance, INT_MAX)))
                print("restore %-38s %d + %d = %d (txid=%s)" % (name, base, excess, new_balance, txid))

            print("\n%d arquivo(s) restaurado(s)" % restored)
        except Exception as e:
            if atomic:
                for rname in touched_names:
                    rpath = os.path.join(data_dir, rname)
                    # determina o mirror pre-restore (stock) para reverter o NBT
                    balance_before = touched_base.get(rname)
                    rprep = (ledger.get("files", {}) or {}).get(rname, {})
                    if balance_before is None:
                        balance_before = rprep.get("balance_before_restore")
                    if balance_before is None:
                        # fallback: procura no journal de restore COMMITTED
                        for j in jn.list_journals(world_arg):
                            if (j.get("file") == rname and j.get("op") == "restore"
                                    and j.get("state") == "COMMITTED"
                                    and j.get("balance_before") is not None):
                                balance_before = j.get("balance_before")
                                break
                    try:
                        if os.path.isfile(rpath):
                            rn, rnode = nbt.load(rpath)
                            rpersisted = nbt.player_persisted(rnode)
                            if rpersisted is not None:
                                # remove autoridade LONG reintroduzida pelo restore
                                rpersisted.pop("jrmcTpL", None)
                                rpersisted.pop("jrmcTplong", None)
                                if balance_before is not None:
                                    mirror_val = balance_before
                                    if mirror_val > INT_MAX:
                                        mirror_val = INT_MAX
                                    rpersisted["jrmcTpint"] = (nbt.TAG_INT, int(mirror_val))
                                nbt.atomic_save(rpath, rn, rnode)
                    except Exception:
                        pass
                    # reverte estado do ledger para o preparado (nao restaurado)
                    try:
                        if rname in (ledger.get("files") or {}):
                            e2 = dict(ledger["files"][rname])
                            e2["restored"] = False
                            e2["state"] = "PREPARED"
                            e2.pop("txid_restore", None)
                            e2.pop("balance_after", None)
                            e2.pop("restored_at", None)
                            ledger["files"][rname] = e2
                            jn.save_ledger(ledger_path, ledger)
                    except Exception:
                        pass
                    # marca journals de restore como ABORTED
                    for j in jn.list_journals(world_arg):
                        if j.get("file") == rname and j.get("op") == "restore" and j.get("state") == "COMMITTED":
                            j["state"] = "ABORTED"
                            j["reason"] = "atomic rollback: %s" % e
                            jn.write_journal(world_arg, j)
                print("ATOMIC ROLLBACK: %s" % e)
            raise
    finally:
        lock.release()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True, help="diretorio do servidor ou do mundo")
    parser.add_argument("--dry-run", action="store_true", help="mostra o que faria, sem gravar")
    parser.add_argument("--diff", action="store_true", help="mostra diff detalhado por arquivo")
    parser.add_argument("--atomic", action="store_true", help="restauracao atomica por mundo (rollback em falha)")
    args = parser.parse_args()
    restore_world(args.world, dry_run=args.dry_run, diff=args.diff, atomic=args.atomic)


if __name__ == "__main__":
    main()
