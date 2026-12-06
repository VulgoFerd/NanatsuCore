"""Prepara um mundo BigTP para rodar com a build stock (rollback).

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

    if backup_hash != current_hash:
        raise jn.InconsistentState(
            "backup antigo sem hash confiavel e divergente do playerdata "
            "(backup=%s, atual=%s); resolucao explicita necessaria"
            % (backup_hash, current_hash))
    return backup_hash


def _cycle_completed(ledger):
    """Indica se um ciclo completo prepare->restore ja foi concluido para o
    mundo (algum playerdata com restored=True e nenhum pendente)."""
    if not ledger or not isinstance(ledger.get("files"), dict):
        return False
    files = ledger["files"]
    if not files:
        return False
    has_restored = False
    has_pending = False
    for entry in files.values():
        if not isinstance(entry, dict):
            has_pending = True
            continue
        if entry.get("restored") is True:
            has_restored = True
        state = entry.get("state")
        if state in ("PREPARED", "ABORTED", "SUSPECT"):
            has_pending = True
        elif state == "COMMITTED" and not entry.get("restored"):
            has_pending = True
        elif state not in ("COMMITTED", None):
            has_pending = True
    return has_restored and not has_pending


def _first_restored_txid(ledger):
    for entry in (ledger.get("files") or {}).values():
        if isinstance(entry, dict) and entry.get("restored") is True:
            return entry.get("txid")
    return None


def _first_restored_at(ledger):
    for entry in (ledger.get("files") or {}).values():
        if isinstance(entry, dict) and entry.get("restored") is True:
            return entry.get("restored_at")
    return None


def prepare_world(world_arg, dry_run=False):
    data_dir = jn.playerdata_dir(world_arg)
    broot = jn.backup_root(world_arg)
    ledger_path = os.path.join(broot, jn.LEDGER_NAME)

    if dry_run:
        ledger = jn.load_ledger(ledger_path) if os.path.isfile(ledger_path) else {"schema_version": jn.SCHEMA_VERSION, "files": {}}
        # Politica de ciclo unico (mesma da execucao normal): dry-run nao pode
        # apresentar a operacao como permitida quando o ciclo ja foi concluido.
        if _cycle_completed(ledger):
            print("REJEITADO — ciclo unico ja concluido para este mundo. Uma nova preparacao nao e suportada.")
            return
        pendings = [e for e in (ledger.get("files") or {}).values()
                    if e.get("state") not in ("COMMITTED", None)]
        if pendings:
            print("dry-run: transacao pendente detectada; execute em modo normal para recuperar")
            return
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

    # Pre-check somente leitura (sem lock): identifica ciclo concluido antes de
    # qualquer escrita. Revalidado sob lock abaixo (concorrencia).
    if os.path.isfile(ledger_path):
        try:
            _pre_ledger = jn.load_ledger(ledger_path)
            if _cycle_completed(_pre_ledger):
                raise jn.InconsistentState(
                    "REJEITADO — ciclo unico ja concluido para este mundo. "
                    "Uma nova preparacao nao e suportada (txid=%s, restaurado_em=%s). "
                    "Use um backup novo do mundo para iniciar outro ciclo."
                    % (_first_restored_txid(_pre_ledger), _first_restored_at(_pre_ledger)))
        except jn.RollbackError:
            raise
        except Exception:
            pass

    lock = jn.acquire_lock(world_arg)
    try:
        jn.recover_pending(world_arg)
        jn.migrate_old_ledger(world_arg)
        ledger = jn.load_ledger(ledger_path)

        # Revalidacao sob lock (concorrencia): outro processo pode ter concluido
        # um ciclo entre o pre-check e a aquisicao do lock.
        if _cycle_completed(ledger):
            raise jn.InconsistentState(
                "REJEITADO — ciclo unico ja concluido para este mundo. "
                "Uma nova preparacao nao e suportada (txid=%s, restaurado_em=%s). "
                "Use um backup novo do mundo para iniciar outro ciclo."
                % (_first_restored_txid(ledger), _first_restored_at(ledger)))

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

            if state == "SUSPECT":
                raise jn.InconsistentState("transacao SUSPECT para %s; resolucao manual necessaria" % name)
            if state in ("PREPARED", "COMMITTED") and not (entry.get("prepared") is False):
                a_cur, m_cur = nbt.read_tp(persisted)
                if a_cur is None and m_cur == entry.get("mirror_after"):
                    print("keep  %-40s ja preparado (txid=%s, estado=%s)" % (name, entry.get("txid"), state))
                    continue
            if state in ("PREPARED", "COMMITTED"):
                a_cur, m_cur = nbt.read_tp(persisted)
                if not (a_cur is None and m_cur == entry.get("mirror_after")):
                    raise jn.InconsistentState(
                        "ledger incompativel para %s: estado=%s (NBT nao no estado preparado)" % (name, state))

            # ABORTED: reset entry
            if state == "ABORTED":
                ledger["files"].pop(name, None)
                entry = {}
                state = None

            backup_path = os.path.join(broot, name)
            recorded_original = (entry.get("hashes") or {}).get("original")
            backup_hash = _ensure_backup(path, backup_path, recorded_original)

            txid = str(uuid.uuid4())
            original_hash = jn.sha256_file(path)

            ledger["files"][name] = {
                "txid": txid,
                "op": "prepare",
                "state": "PREPARED",
                "file": name,
                "authority_before": authority,
                "mirror_before": mirror,
                "mirror_after": new_mirror,
                "excess": excess,
                "balance": balance,
                "prepared": False,
                "hashes": {
                    "original": original_hash,
                    "backup": backup_hash,
                },
                "schema_version": jn.SCHEMA_VERSION,
                "created_at": datetime.datetime.now().isoformat(timespec="seconds"),
            }
            jn.save_ledger(ledger_path, ledger)
            jn._maybe_fault("after_prepare_ledger")

            persisted["jrmcTpint"] = (nbt.TAG_INT, new_mirror)
            persisted.pop("jrmcTpL", None)
            persisted.pop("jrmcTplong", None)
            nbt.atomic_save(path, root_name, root_node)
            jn._maybe_fault("after_prepare_nbt")

            rn2, rn2node = nbt.load(path)
            p2 = nbt.player_persisted(rn2node)
            a2, m2 = nbt.read_tp(p2) if p2 is not None else (None, None)
            if not (a2 is None and m2 == new_mirror):
                shutil.copy2(backup_path, path)
                ledger["files"][name]["state"] = "ABORTED"
                ledger["files"][name]["reason"] = "verificacao pos-escrita falhou"
                jn.save_ledger(ledger_path, ledger)
                raise jn.RollbackError("verificacao pos-escrita falhou para %s" % name)

            modified_hash = jn.sha256_file(path)

            ledger["files"][name].update({
                "state": "COMMITTED",
                "prepared": True,
                "prepared_at": datetime.datetime.now().isoformat(timespec="seconds"),
                "hashes": {
                    "original": original_hash,
                    "backup": backup_hash,
                    "modified": modified_hash,
                },
            })
            jn.save_ledger(ledger_path, ledger)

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
