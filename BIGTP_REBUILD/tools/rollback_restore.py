"""Devolve o excesso de TP guardado pelo rollback_prepare.py.

Uso:
    python BIGTP_REBUILD/tools/rollback_restore.py --world <servidor> [--dry-run]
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


def _find_prepare_entry(ledger, name):
    entry = ledger["files"].get(name)
    if not entry or not entry.get("prepared"):
        return None
    return entry


def _validate_mirror(persisted):
    """Retorna (ok, mirror, node) validando jrmcTpint (TAG_INT, nao-negativo)."""
    if not isinstance(persisted, dict):
        return False, None, None
    node = persisted.get("jrmcTpint")
    if not (isinstance(node, tuple) and node[0] == nbt.TAG_INT):
        return False, None, node
    if node[1] < 0:
        return False, None, node
    return True, node[1], node


def restore_world(world_arg, dry_run=False):
    data_dir = jn.playerdata_dir(world_arg)
    broot = jn.backup_root(world_arg)
    ledger_path = os.path.join(broot, jn.LEDGER_NAME)
    if not os.path.isfile(ledger_path):
        raise jn.RollbackError("ledger nao encontrado em %s (rode rollback_prepare.py antes)" % ledger_path)

    if dry_run:
        try:
            jn.recover_pending(world_arg)
        except Exception:
            pass
        ledger = jn.load_ledger(ledger_path)
        pendings = [e for e in (ledger.get("files") or {}).values()
                    if e.get("state") not in ("COMMITTED", None)]
        if pendings:
            print("dry-run: transacao pendente detectada; execute sem --dry-run para recuperar")
            return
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
            ok, m, _ = _validate_mirror(persisted) if persisted is not None else (False, None, None)
            if authority is None and not ok:
                print("suspect %-38s espelho INT (jrmcTpint) ausente/invalido/negativo [dry-run]" % name)
                continue
            base = authority if authority is not None else mirror
            new_balance = base + excess
            if new_balance > LONG_MAX:
                new_balance = LONG_MAX
            print("restore %-38s %d + %d = %d [dry-run]" % (name, base, excess, new_balance))
            restored += 1
        print("\n%d arquivo(s) avaliado(s) | nenhum arquivo alterado (dry-run)" % restored)
        return

    lock = jn.acquire_lock(world_arg)
    try:
        jn.migrate_old_ledger(world_arg)
        jn.recover_pending(world_arg)
        ledger = jn.load_ledger(ledger_path)

        restored = 0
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

            excess = int(prep_entry.get("excess") or 0)
            txid_prepare = prep_entry.get("txid")

            root_name, root_node = nbt.load(path)
            persisted = nbt.player_persisted(root_node)
            if persisted is None:
                raise jn.RollbackError("sem ForgeData/PlayerPersisted em %s" % name)
            authority, mirror = nbt.read_tp(persisted)

            aborted_restore = False
            if aborted_restore and authority is not None:
                pass

            ok, m, node = _validate_mirror(persisted)
            if authority is None and not ok:
                reason = "espelho INT (jrmcTpint) ausente, tipo NBT invalido ou negativo em %s" % name
                # mark suspect in ledger
                e2 = dict(prep_entry)
                e2["state"] = "SUSPECT"
                e2["reason"] = reason
                ledger["files"][name] = e2
                jn.save_ledger(ledger_path, ledger)
                raise jn.SuspectState(reason)

            base = authority if authority is not None else mirror

            if authority is not None:
                balance_after_expected = base + excess
                if balance_after_expected > LONG_MAX:
                    balance_after_expected = LONG_MAX
                if authority == balance_after_expected and prep_entry.get("restored"):
                    print("keep  %-40s ja restaurado" % name)
                    continue
                raise jn.InconsistentState(
                    "autoridade LONG ja existente em %s (authority=%d); "
                    "restauracao recusada para evitar duplicacao" % (name, authority))

            if not txid_prepare:
                raise jn.InconsistentState("prepare sem txid em %s" % name)

            txid = str(uuid.uuid4())
            new_balance = base + excess
            if new_balance > LONG_MAX:
                new_balance = LONG_MAX

            # salva estado PREPARED antes de tocar no NBT
            prep_entry["txid_restore"] = txid
            prep_entry["state"] = "PREPARED"
            prep_entry["balance_before_restore"] = base
            prep_entry["balance_after"] = new_balance
            ledger["files"][name] = prep_entry
            jn.save_ledger(ledger_path, ledger)

            persisted["jrmcTpL"] = (nbt.TAG_LONG, new_balance)
            persisted["jrmcTpint"] = (nbt.TAG_INT, min(new_balance, INT_MAX))
            nbt.atomic_save(path, root_name, root_node)

            rn2, rn2node = nbt.load(path)
            p2 = nbt.player_persisted(rn2node)
            a2, m2 = nbt.read_tp(p2) if p2 is not None else (None, None)
            if a2 != new_balance:
                # reverte para preparado
                persisted["jrmcTpint"] = (nbt.TAG_INT, int(prep_entry.get("mirror_after") or INT_MAX))
                persisted.pop("jrmcTpL", None)
                persisted.pop("jrmcTplong", None)
                nbt.atomic_save(path, root_name, root_node)
                prep_entry["state"] = "ABORTED"
                prep_entry["reason"] = "verificacao pos-escrita falhou"
                ledger["files"][name] = prep_entry
                jn.save_ledger(ledger_path, ledger)
                raise jn.RollbackError("verificacao pos-escrita falhou para %s" % name)

            prep_entry["restored"] = True
            prep_entry["restored_at"] = datetime.datetime.now().isoformat(timespec="seconds")
            prep_entry["state"] = "COMMITTED"
            prep_entry.setdefault("hashes", {})["restored"] = jn.sha256_file(path)
            ledger["files"][name] = prep_entry
            jn.save_ledger(ledger_path, ledger)

            restored += 1
            print("restore %-38s %d + %d = %d (txid=%s)" % (name, base, excess, new_balance, txid))

        print("\n%d arquivo(s) restaurado(s)" % restored)
    finally:
        lock.release()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True, help="diretorio do servidor ou do mundo")
    parser.add_argument("--dry-run", action="store_true", help="mostra o que faria, sem gravar")
    args = parser.parse_args()
    restore_world(args.world, dry_run=args.dry_run)


if __name__ == "__main__":
    main()
