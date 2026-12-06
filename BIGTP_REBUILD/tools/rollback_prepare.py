"""Prepara um mundo BigTP para rodar com a build stock (rollback) — versao transacional.

Protocolo (ver bigtp_journal.py):
  1. Validar playerdata e valores.
  2. Adquirir lock.
  3. Recuperar transacoes pendentes.
  4. Idempotencia: transacao ja COMMITTED/PREPARED compativel -> no-op.
  5. Backup verificavel (hash) + criacao atomica.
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
import uuid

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


def _atomic_backup(src, dst):
    """Copia src -> dst de forma atomica e recuperavel."""
    directory = os.path.dirname(os.path.abspath(dst)) or "."
    os.makedirs(directory, exist_ok=True)
    tmp = dst + (".tmp.%d" % os.getpid())
    shutil.copy2(src, tmp)
    try:
        with open(tmp, "rb") as f:
            os.fsync(f.fileno())
    except OSError:
        pass
    os.replace(tmp, dst)
    try:
        dirfd = os.open(directory, os.O_RDONLY)
        try:
            os.fsync(dirfd)
        finally:
            os.close(dirfd)
    except (OSError, AttributeError):
        pass


def _ensure_backup(path, backup_path, recorded_original_hash):
    """Garante backup verificavel. Retorna hash do backup.

    - Se backup nao existe: cria atomicamente.
    - Se backup existe: exige correspondencia com o hash registrado (se houver)
      ou, para backups antigos sem hash, exige que backup == playerdata atual.
    """
    if not os.path.isfile(backup_path):
        _atomic_backup(path, backup_path)
        return jn.sha256_file(backup_path)

    backup_hash = jn.sha256_file(backup_path)
    current_hash = jn.sha256_file(path)

    if recorded_original_hash:
        if backup_hash != recorded_original_hash:
            raise jn.InconsistentState(
                "backup existente com hash divergente do registrado (%s != %s)"
                % (backup_hash, recorded_original_hash))
        return backup_hash

    # backup antigo sem hash confiavel: so aceita se backup == playerdata atual
    if backup_hash != current_hash:
        raise jn.InconsistentState(
            "backup antigo sem hash confiavel e divergente do playerdata "
            "(backup=%s, atual=%s); resolucao explicita necessaria"
            % (backup_hash, current_hash))
    return backup_hash


def prepare_world(world_arg, dry_run=False):
    data_dir = jn.playerdata_dir(world_arg)
    broot = jn.backup_root(world_arg)
    ledger_path = os.path.join(broot, jn.LEDGER_NAME)

    # dry-run: somente leitura (nao cria nenhum diretorio/arquivo)
    if dry_run:
        allj = jn.list_journals(world_arg)
        pendings = [j for j in allj if j.get("state") != "COMMITTED"]
        if pendings:
            print("dry-run: transacao pendente detectada (txid=%s, estado=%s); "
                  "execute sem --dry-run para recuperar"
                  % (pendings[0].get("txid"), pendings[0].get("state")))
            return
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
            a_cur, m_cur = nbt.read_tp(persisted)
            entry = ledger["files"].get(name, {})
            state = entry.get("state")
            if state in ("PREPARED", "COMMITTED") and a_cur is None and m_cur == entry.get("mirror_after"):
                print("keep  %-40s ja preparado (txid=%s, estado=%s) [dry-run]"
                      % (name, entry.get("txid"), state))
            else:
                print("prep  %-40s saldo=%d -> espelho=%d, excesso=%d [dry-run]"
                      % (name, balance, new_mirror, excess))
            changed += 1
        print("\n%d arquivo(s) avaliado(s) | nenhum arquivo alterado (dry-run)" % changed)
        return

    lock = jn.acquire_lock(world_arg)
    try:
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

            # ABORTED: permitir reexecucao manual (limpa entrada do ledger)
            aborted = any(j.get("state") == "ABORTED" and j.get("file") == name
                          for j in jn.list_journals(world_arg))
            if aborted:
                ledger["files"].pop(name, None)
                entry = {}
                state = None

            if state == "SUSPECT":
                raise jn.InconsistentState("transacao SUSPECT para %s; resolucao manual necessaria" % name)
            if state in ("PREPARED", "COMMITTED") and a_cur is None and m_cur == entry.get("mirror_after"):
                print("keep  %-40s ja preparado (txid=%s, estado=%s)" % (name, entry.get("txid"), state))
                continue
            if state in ("PREPARED", "COMMITTED"):
                raise jn.InconsistentState(
                    "ledger incompativel para %s: estado=%s (NBT nao no estado preparado)" % (name, state))

            backup_path = os.path.join(broot, name)
            recorded_original = (entry.get("hashes") or {}).get("original")
            backup_hash = _ensure_backup(path, backup_path, recorded_original)
            jn._maybe_fault("after_backup")

            txid = str(uuid.uuid4())
            original_hash = jn.sha256_file(path)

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

            persisted["jrmcTpint"] = (nbt.TAG_INT, new_mirror)
            persisted.pop("jrmcTpL", None)
            persisted.pop("jrmcTplong", None)
            nbt.atomic_save(path, root_name, root_node)
            jn._maybe_fault("after_nbt_write")

            rn2, rn2node = nbt.load(path)
            p2 = nbt.player_persisted(rn2node)
            a2, m2 = nbt.read_tp(p2) if p2 is not None else (None, None)
            if not (a2 is None and m2 == new_mirror):
                shutil.copy2(backup_path, path)
                jentry["state"] = "ABORTED"
                jentry["reason"] = "verificacao pos-escrita falhou (authority=%r, mirror=%r)" % (a2, m2)
                jn.write_journal(world_arg, jentry)
                raise jn.RollbackError("verificacao pos-escrita falhou para %s" % name)
            modified_hash = jn.sha256_file(path)
            jn._maybe_fault("after_nbt_verify")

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

            jentry["state"] = "COMMITTED"
            jentry["hashes"]["modified"] = modified_hash
            jentry["committed_at"] = datetime.datetime.now().isoformat(timespec="seconds")
            jn.write_journal(world_arg, jentry)

            changed += 1
            print("prep  %-40s saldo=%d -> espelho=%d, excesso=%d (txid=%s)"
                  % (name, balance, new_mirror, excess, txid))

        print("\n%d arquivo(s) preparado(s) | backup em %s" % (changed, broot))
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
