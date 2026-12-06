"""Prepara um mundo BigTP para rodar com a build stock (rollback) — versao transacional.

Protocolo (ver bigtp_journal.py):
  1. Validar playerdata e valores.
  2. Adquirir lock por mundo.
  3. Recuperar transacoes pendentes.
  4. Idempotencia: transacao ja COMMITTED/PREPARED compativel -> no-op.
  5. Backup verificavel (hash).
  6. Journal PREPARED (fsync) antes de tocar no NBT.
  7. NBT atomico (temp + fsync + replace).
  8. Verificar NBT resultante.
  9. Ledger COMMITTED (atomico).
  10. Journal COMMITTED.

Uso:
    python BIGTP_REBUILD/tools/rollback_prepare.py --world <servidor> [--dry-run]
"""

import argparse
import datetime
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_journal as jn
import bigtp_nbt as nbt

INT_MAX = nbt.INT_MAX


def _validate_playerdata(path):
    root_name, root_node = nbt.load(path)
    persisted = nbt.player_persisted(root_node)
    if persisted is None:
        return None
    authority, mirror = nbt.read_tp(persisted)
    balance = authority if authority is not None else (mirror if mirror is not None else 0)
    if balance < 0:
        raise jn.RollbackError("saldo negativo em %s: %d" % (os.path.basename(path), balance))
    excess = max(0, balance - INT_MAX)
    new_mirror = min(balance, INT_MAX)
    return root_name, root_node, persisted, authority, mirror, balance, excess, new_mirror


def prepare_world(world_arg, dry_run=False):
    data_dir = jn.playerdata_dir(world_arg)
    broot = jn.backup_root(world_arg)
    ledger_path = os.path.join(broot, jn.LEDGER_NAME)
    os.makedirs(broot, exist_ok=True)

    lock = jn.acquire_lock(world_arg)
    try:
        # recuperacao de pendentes
        jn.recover_pending(world_arg)

        jn.migrate_old_ledger(world_arg)
        ledger = jn.load_ledger(ledger_path)

        changed = 0
        for name in sorted(os.listdir(data_dir)):
            if not name.endswith(".dat"):
                continue
            path = os.path.join(data_dir, name)
            res = _validate_playerdata(path)
            if res is None:
                print("skip  %-40s sem ForgeData/PlayerPersisted" % name)
                continue
            root_name, root_node, persisted, authority, mirror, balance, excess, new_mirror = res

            entry = ledger["files"].get(name, {})
            state = entry.get("state")
            a_cur, m_cur = nbt.read_tp(persisted)

            # idempotencia: NBT ja no estado preparado -> no-op
            if state == "SUSPECT":
                raise jn.InconsistentState("transacao SUSPECT para %s; resolucao manual necessaria" % name)
            if state in ("PREPARED", "COMMITTED") and a_cur is None and m_cur == entry.get("mirror_after"):
                print("keep  %-40s ja preparado (txid=%s, estado=%s)" % (name, entry.get("txid"), state))
                continue
            if state in ("PREPARED", "COMMITTED"):
                raise jn.InconsistentState(
                    "ledger incompativel para %s: estado=%s, mirror_after=%r (esperado %r), excess=%r (esperado %r)"
                    % (name, state, entry.get("mirror_after"), new_mirror, entry.get("excess"), excess))

            if dry_run:
                print("prep  %-40s saldo=%d -> espelho=%d, excesso=%d (dry-run)" % (name, balance, new_mirror, excess))
                changed += 1
                continue

            # backup verificavel
            backup_path = os.path.join(broot, name)
            if os.path.isfile(backup_path):
                # se ja existe, deve bater com o hash original registrado (se houver)
                rec_orig = (entry.get("hashes") or {}).get("original")
                if rec_orig and jn.sha256_file(backup_path) != rec_orig and jn.sha256_file(path) != rec_orig:
                    raise jn.InconsistentState("backup existente com hash divergente para %s" % name)
            else:
                shutil.copy2(path, backup_path)
            # fsync do backup
            try:
                with open(backup_path, "rb") as bf:
                    os.fsync(bf.fileno())
            except OSError:
                pass
            jn._maybe_fault("after_backup")

            txid = str(__import__("uuid").uuid4())
            original_hash = jn.sha256_file(path)
            backup_hash = jn.sha256_file(backup_path)

            # journal PREPARED (antes do NBT)
            jentry = {
                "txid": txid,
                "op": "prepare",
                "file": name,
                "state": "PREPARED",
                "authority_before": authority,
                "mirror_before": mirror,
                "mirror_after": new_mirror,
                "excess": excess,
                "balance": balance,
                "hashes": {
                    "original": original_hash,
                    "backup": backup_hash,
                },
                "created_at": datetime.datetime.now().isoformat(timespec="seconds"),
            }
            jn.write_journal(world_arg, jentry)
            jn._maybe_fault("after_journal_prepared")

            # aplicar NBT
            persisted["jrmcTpint"] = (nbt.TAG_INT, new_mirror)
            persisted.pop("jrmcTpL", None)
            persisted.pop("jrmcTplong", None)
            nbt.atomic_save(path, root_name, root_node)
            jn._maybe_fault("after_nbt_write")

            # verificar NBT
            rn2, rn2node = nbt.load(path)
            p2 = nbt.player_persisted(rn2node)
            a2, m2 = nbt.read_tp(p2) if p2 is not None else (None, None)
            if not (a2 is None and m2 == new_mirror):
                # tenta restaurar backup
                shutil.copy2(backup_path, path)
                jentry["state"] = "ABORTED"
                jentry["reason"] = "verificacao pos-escrita falhou (authority=%r, mirror=%r)" % (a2, m2)
                jn.write_journal(world_arg, jentry)
                raise jn.RollbackError("verificacao pos-escrita falhou para %s" % name)
            modified_hash = jn.sha256_file(path)
            jn._maybe_fault("after_nbt_verify")

            # ledger COMMITTED
            ledger["files"][name] = {
                "txid": txid,
                "state": "COMMITTED",
                "authority_before": authority,
                "mirror_before": mirror,
                "mirror_after": new_mirror,
                "excess": excess,
                "balance": balance,
                "prepared": True,
                "prepared_at": datetime.datetime.now().isoformat(timespec="seconds"),
                "hashes": {
                    "original": original_hash,
                    "backup": backup_hash,
                    "modified": modified_hash,
                },
                "schema_version": jn.SCHEMA_VERSION,
            }
            jn.save_ledger(ledger_path, ledger)
            jn._maybe_fault("after_ledger_commit")

            # journal COMMITTED
            jentry["state"] = "COMMITTED"
            jentry["hashes"]["modified"] = modified_hash
            jentry["committed_at"] = datetime.datetime.now().isoformat(timespec="seconds")
            jn.write_journal(world_arg, jentry)

            changed += 1
            print("prep  %-40s saldo=%d -> espelho=%d, excesso=%d (txid=%s)"
                  % (name, balance, new_mirror, excess, txid))

        print("\n%d arquivo(s) preparado(s) | backup em %s" % (changed, broot))
        if dry_run:
            print("(dry-run: nada foi gravado)")
    finally:
        lock.release()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True, help="diretorio do servidor ou do mundo")
    parser.add_argument("--dry-run", action="store_true", help="mostra o que faria, sem gravar")
    args = parser.parse_args()
    prepare_world(args.world, dry_run=args.dry_run)


if __name__ == "__main__":
    main()
