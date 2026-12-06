"""Journal transacional e utilitarios de integridade para o rollback.

Estados de uma transacao:
    PREPARED   - intencao registrada, NBT pode ou nao ter sido alterado
    COMMITTED  - NBT alterado e verificado, ledger atualizado
    ABORTED    - operacao desfeita usando o backup
    SUSPECT    - playerdata divergiu do esperado; requer resolucao manual

O journal e a fonte de verdade para recuperacao apos crash. O ledger e a visao
consolidada para o usuario. Os dois sao atualizados em sequencia; se o processo
cair entre eles, a recuperacao reconcilia usando hashes e o backup.
"""

import hashlib
import json
import os
import time
import uuid

BACKUP_DIRNAME = "bigtp_rollback_backup"
JOURNAL_DIRNAME = "journal"
LOCK_NAME = ".rollback.lock"
LEDGER_NAME = "ledger.json"
SCHEMA_VERSION = 2

# Fault injection: definir BIGTP_FAULT_STAGE ou bigtp_journal.FAULT_STAGE para o
# nome da etapa em que deve ser levantada FaultInjected. Usado pelos testes.
FAULT_STAGE = None
FAULT_ENV = "BIGTP_FAULT_STAGE"


class FaultInjected(Exception):
    def __init__(self, stage):
        super().__init__("fault injected at stage: %s" % stage)
        self.stage = stage


class RollbackError(Exception):
    pass


class InconsistentState(RollbackError):
    pass


class SuspectState(InconsistentState):
    """Estado SUSPECT estrutural: subclasse de InconsistentState para compatibilidade."""
    pass


def _maybe_fault(stage):
    target = FAULT_STAGE
    if target is None:
        target = os.environ.get(FAULT_ENV)
    if target == stage:
        raise FaultInjected(stage)


def set_fault_stage(stage):
    global FAULT_STAGE
    FAULT_STAGE = stage


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def atomic_write_text(path, text):
    atomic_write_bytes(path, text.encode("utf-8"))


def atomic_write_bytes(path, data):
    directory = os.path.dirname(os.path.abspath(path)) or "."
    os.makedirs(directory, exist_ok=True)
    fd, tmp = -1, None
    try:
        fd, tmp = _mkstemp(directory)
        with os.fdopen(fd, "wb") as f:
            fd = -1
            f.write(data)
            f.flush()
            try:
                os.fsync(f.fileno())
            except (OSError, AttributeError):
                pass
        os.replace(tmp, path)
        tmp = None
        try:
            dirfd = os.open(directory, os.O_RDONLY)
            try:
                os.fsync(dirfd)
            finally:
                os.close(dirfd)
        except (OSError, AttributeError):
            pass
    except Exception:
        if fd != -1:
            try:
                os.close(fd)
            except OSError:
                pass
        if tmp is not None:
            try:
                os.unlink(tmp)
            except OSError:
                pass
        raise


def _mkstemp(directory):
    import tempfile
    fd, tmp = tempfile.mkstemp(prefix=".rollback.", suffix=".tmp", dir=directory)
    return fd, tmp


# ---------- lock ----------

def _pid_alive(pid):
    """Verifica se um PID esta vivo de forma cross-platform."""
    if pid is None:
        return None  # desconhecido
    try:
        pid = int(pid)
    except (ValueError, TypeError):
        return None
    if pid <= 0:
        return None
    # POSIX
    try:
        os.kill(pid, 0)
        return True
    except ProcessLookupError:
        return False
    except PermissionError:
        return True  # existe, sem permissao
    except (OSError, NotImplementedError, AttributeError):
        pass
    # Windows fallback
    try:
        import subprocess
        out = subprocess.run(
            ["tasklist", "/FI", "PID eq %d" % pid, "/NH"],
            capture_output=True, text=True, timeout=5)
        return str(pid) in (out.stdout or "")
    except Exception:
        return None


class Lock:
    def __init__(self, path):
        self.path = path
        self.fd = None
        self.token = None

    def _read_owner(self):
        try:
            with open(self.path, "r") as f:
                lines = f.read().splitlines()
            pid = lines[0].strip() if lines else ""
            token = lines[1].strip() if len(lines) > 1 else ""
            return pid, token
        except (OSError, ValueError):
            return None, None

    def acquire(self, timeout=30.0):
        import uuid as _u
        self.token = str(_u.uuid4())
        deadline = time.time() + timeout
        while True:
            try:
                self.fd = os.open(self.path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o644)
                try:
                    os.write(self.fd, ("%d\n%s\n" % (os.getpid(), self.token)).encode("ascii"))
                    os.fsync(self.fd)
                except OSError:
                    pass
                return
            except FileExistsError:
                pid, token = self._read_owner()
                alive = _pid_alive(pid)
                # remove apenas se o proprietario estiver morto (PID conhecido e nao vivo)
                if alive is False:
                    try:
                        os.unlink(self.path)
                        continue
                    except OSError:
                        pass
                # PID vivo ou desconhecido: nao remover por idade; esperar
                if time.time() >= deadline:
                    raise RollbackError(
                        "nao foi possivel adquirir lock: %s (proprietario pid=%s, vivo=%s)"
                        % (self.path, pid, alive))
                time.sleep(0.2)

    def release(self):
        # libera apenas se o token confere
        if self.fd is not None:
            try:
                os.close(self.fd)
            except OSError:
                pass
            self.fd = None
        try:
            pid, token = self._read_owner()
            if token == self.token:
                os.unlink(self.path)
        except OSError:
            pass

    def __enter__(self):
        self.acquire()
        return self

    def __exit__(self, *exc):
        self.release()
        return False


def backup_root(world_arg):
    if os.path.basename(os.path.abspath(world_arg)) == "world":
        return os.path.join(os.path.dirname(os.path.abspath(world_arg)), BACKUP_DIRNAME)
    return os.path.join(os.path.abspath(world_arg), BACKUP_DIRNAME)


def playerdata_dir(world_arg):
    if os.path.isdir(os.path.join(world_arg, "playerdata")):
        return os.path.abspath(os.path.join(world_arg, "playerdata"))
    candidate = os.path.join(world_arg, "world", "playerdata")
    if os.path.isdir(candidate):
        return os.path.abspath(candidate)
    raise RollbackError("nao encontrei playerdata/ em %s" % world_arg)


def journal_dir(world_arg):
    return os.path.join(backup_root(world_arg), JOURNAL_DIRNAME)


def lock_path(world_arg):
    return os.path.join(backup_root(world_arg), LOCK_NAME)


def acquire_lock(world_arg, timeout=30.0):
    os.makedirs(backup_root(world_arg), exist_ok=True)
    lk = Lock(lock_path(world_arg))
    lk.acquire(timeout=timeout)
    return lk


# ---------- ledger ----------

def load_ledger(path):
    if not os.path.isfile(path):
        return {"schema_version": SCHEMA_VERSION, "files": {}}
    with open(path, "r", encoding="utf-8") as f:
        ledger = json.load(f)
    ledger.setdefault("schema_version", 1)
    ledger.setdefault("files", {})
    # migracao segura: garante campos minimos em entradas antigas
    for name, entry in list(ledger["files"].items()):
        entry.setdefault("txid", None)
        entry.setdefault("state", _legacy_state(entry))
        entry.setdefault("hashes", {})
        entry.setdefault("schema_version", ledger["schema_version"])
    return ledger


def _legacy_state(entry):
    if entry.get("restored"):
        return "COMMITTED"  # restore concluido
    if entry.get("prepared"):
        return "PREPARED"
    return "UNKNOWN"


def save_ledger(path, ledger):
    ledger["schema_version"] = SCHEMA_VERSION
    atomic_write_text(path, json.dumps(ledger, indent=2, sort_keys=True) + "\n")


# ---------- journal ----------

def _journal_path(world_arg, txid):
    return os.path.join(journal_dir(world_arg), "%s.json" % txid)


def write_journal(world_arg, entry):
    os.makedirs(journal_dir(world_arg), exist_ok=True)
    entry = dict(entry)
    entry["updated_at"] = time.strftime("%Y-%m-%dT%H:%M:%S")
    atomic_write_text(_journal_path(world_arg, entry["txid"]), json.dumps(entry, indent=2, sort_keys=True) + "\n")


def read_journal(world_arg, txid):
    path = _journal_path(world_arg, txid)
    if not os.path.isfile(path):
        return None
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def list_journals(world_arg):
    jd = journal_dir(world_arg)
    if not os.path.isdir(jd):
        return []
    out = []
    for fn in os.listdir(jd):
        if fn.endswith(".json"):
            try:
                with open(os.path.join(jd, fn), "r", encoding="utf-8") as f:
                    out.append(json.load(f))
            except (OSError, ValueError):
                continue
    return out


def migrate_old_ledger(world_arg):
    """Gera journals para entradas antigas sem txid, preservando o ledger."""
    ledger_path = os.path.join(backup_root(world_arg), LEDGER_NAME)
    ledger = load_ledger(ledger_path)
    changed = False
    for name, entry in ledger["files"].items():
        if entry.get("txid"):
            continue
        txid = str(uuid.uuid4())
        entry["txid"] = txid
        # journal correspondente
        jpath = _journal_path(world_arg, txid)
        if not os.path.isfile(jpath):
            jentry = {
                "txid": txid,
                "op": "prepare" if entry.get("prepared") or entry.get("state") in ("PREPARED", "COMMITTED") else "unknown",
                "file": name,
                "state": entry.get("state", "UNKNOWN"),
                "migrated_from_legacy": True,
                "created_at": entry.get("prepared_at") or time.strftime("%Y-%m-%dT%H:%M:%S"),
            }
            os.makedirs(journal_dir(world_arg), exist_ok=True)
            atomic_write_text(jpath, json.dumps(jentry, indent=2, sort_keys=True) + "\n")
        changed = True
    if changed:
        save_ledger(ledger_path, ledger)
    return ledger


# ---------- recovery ----------

def recover_pending(world_arg, apply_prepare_fn=None, apply_restore_fn=None):
    """Reconcilia transacoes nao-COMMITTED. Retorna lista de txids tratados."""
    # apply_* sao callables opcionais injetados pelos scripts para re-aplicar.
    treated = []
    for j in list_journals(world_arg):
        state = j.get("state")
        if state == "COMMITTED":
            # Durante a janela stock, o jogo pode modificar legitimamente o
            # playerdata (ganhos/gastos de TP, outros campos). O hash completo
            # do prepare NAO e mais condicao de bloqueio: alteracoes legitimas
            # sao esperadas. Mantemos os hashes como evidencia/historico.
            # Apenas estados estruturalmente invalidos (NBT corrompido,
            # autoridade LONG inesperada, arquivo ausente, persisted ausente)
            # sao marcados SUSPECT, para evitar duplicacao/perda de TP.
            fname = j.get("file")
            if fname:
                # se ja restaurado, o hash do prepare esta obsoleto (ignorar)
                try:
                    ledger_path = os.path.join(backup_root(world_arg), LEDGER_NAME)
                    ledger = load_ledger(ledger_path)
                    entry = ledger.get("files", {}).get(fname, {})
                    if entry.get("restored"):
                        continue
                except Exception:
                    pass
                data_dir = playerdata_dir(world_arg)
                path = os.path.join(data_dir, fname)
                if not os.path.isfile(path):
                    j["state"] = "SUSPECT"
                    j["reason"] = "playerdata ausente"
                    write_journal(world_arg, j)
                    try:
                        ledger_path = os.path.join(backup_root(world_arg), LEDGER_NAME)
                        ledger = load_ledger(ledger_path)
                        if fname in ledger.get("files", {}):
                            ledger["files"][fname]["state"] = "SUSPECT"
                            save_ledger(ledger_path, ledger)
                    except Exception:
                        pass
                    treated.append(j.get("txid"))
                    continue
                suspect_reason = None
                try:
                    import bigtp_nbt as _nbt
                    _rn, _rnode = _nbt.load(path)
                    _persisted = _nbt.player_persisted(_rnode)
                    if _persisted is None:
                        suspect_reason = "ForgeData/PlayerPersisted ausente (estrutura invalida)"
                    else:
                        _authority, _mirror = _nbt.read_tp(_persisted)
                        if _authority is not None:
                            suspect_reason = (
                                "autoridade LONG inesperada durante janela stock "
                                "(authority=%r)" % (_authority,))
                except Exception as _e:
                    suspect_reason = "NBT corrompido: %s" % _e
                if suspect_reason:
                    j["state"] = "SUSPECT"
                    j["reason"] = suspect_reason
                    write_journal(world_arg, j)
                    try:
                        ledger_path = os.path.join(backup_root(world_arg), LEDGER_NAME)
                        ledger = load_ledger(ledger_path)
                        if fname in ledger.get("files", {}):
                            ledger["files"][fname]["state"] = "SUSPECT"
                            save_ledger(ledger_path, ledger)
                    except Exception:
                        pass
                    treated.append(j.get("txid"))
            continue
        # ABORTED e SUSPECT nao sao reaplicados automaticamente: exigem
        # intervencao manual (ou reexecucao explicita do script).
        if state in ("ABORTED", "SUSPECT"):
            treated.append(j.get("txid"))
            continue
        txid = j.get("txid")
        op = j.get("op")
        fname = j.get("file")
        # tenta re-aplicar ou abortar
        if op == "prepare":
            treated.append(_recover_prepare(world_arg, j))
        elif op == "restore":
            treated.append(_recover_restore(world_arg, j))
        else:
            # desconhecido: marca SUSPECT
            j["state"] = "SUSPECT"
            write_journal(world_arg, j)
            treated.append(txid)
    return treated


def _recover_prepare(world_arg, j):
    if j.get("state") in ("ABORTED", "SUSPECT"):
        return j.get("txid")
    txid = j["txid"]
    fname = j["file"]
    data_dir = playerdata_dir(world_arg)
    broot = backup_root(world_arg)
    path = os.path.join(data_dir, fname)
    backup_path = os.path.join(broot, fname)
    ledger_path = os.path.join(broot, LEDGER_NAME)

    # valida backup
    if not os.path.isfile(backup_path):
        j["state"] = "SUSPECT"
        j["reason"] = "backup ausente"
        write_journal(world_arg, j)
        return txid

    # hash do backup
    recorded_backup_hash = (j.get("hashes") or {}).get("backup")
    if recorded_backup_hash and sha256_file(backup_path) != recorded_backup_hash:
        j["state"] = "SUSPECT"
        j["reason"] = "hash do backup divergente"
        write_journal(world_arg, j)
        return txid

    mirror_after = j.get("mirror_after")
    mirror_before = j.get("mirror_before")
    authority_before = j.get("authority_before")

    # le NBT atual
    try:
        import bigtp_nbt as nbt
        root_name, root_node = nbt.load(path)
        persisted = nbt.player_persisted(root_node)
        authority, mirror = nbt.read_tp(persisted) if persisted is not None else (None, None)
    except Exception as e:
        j["state"] = "SUSPECT"
        j["reason"] = "erro ao ler playerdata: %s" % e
        write_journal(world_arg, j)
        return txid

    # caso 1: NBT ja reflete o prepare (sem autoridade, mirror == mirror_after)
    if authority is None and mirror == mirror_after:
        # completa
        _commit_prepare(world_arg, j, path, None)
        return txid

    # caso 2: NBT ainda no estado original (autoridade presente, mirror == mirror_before)
    if authority == authority_before and mirror == mirror_before:
        # re-aplica
        try:
            persisted["jrmcTpint"] = (3, mirror_after)  # TAG_INT=3
            persisted.pop("jrmcTpL", None)
            persisted.pop("jrmcTplong", None)
            nbt.atomic_save(path, root_name, root_node)
            # verifica
            rn2, rn2node = nbt.load(path)
            p2 = nbt.player_persisted(rn2node)
            a2, m2 = nbt.read_tp(p2)
            if a2 is None and m2 == mirror_after:
                _commit_prepare(world_arg, j, path, sha256_file(path))
                return txid
            raise InconsistentState("verificacao pos-reaplicacao falhou")
        except Exception as e:
            # aborta: restaura backup
            try:
                import shutil
                shutil.copy2(backup_path, path)
            except Exception:
                pass
            j["state"] = "ABORTED"
            j["reason"] = "falha ao re-aplicar: %s" % e
            write_journal(world_arg, j)
            return txid

    # caso 3: estado inesperado
    j["state"] = "SUSPECT"
    j["reason"] = "playerdata divergente (authority=%r, mirror=%r)" % (authority, mirror)
    write_journal(world_arg, j)
    return txid


def _commit_prepare(world_arg, j, path, modified_hash):
    import bigtp_nbt as nbt
    broot = backup_root(world_arg)
    ledger_path = os.path.join(broot, LEDGER_NAME)
    ledger = load_ledger(ledger_path)
    fname = j["file"]
    entry = ledger["files"].get(fname, {})
    entry.update({
        "txid": j["txid"],
        "state": "COMMITTED",
        "authority_before": j.get("authority_before"),
        "mirror_before": j.get("mirror_before"),
        "mirror_after": j.get("mirror_after"),
        "excess": j.get("excess"),
        "prepared": True,
        "prepared_at": entry.get("prepared_at") or j.get("created_at"),
        "hashes": {
            "original": (j.get("hashes") or {}).get("original"),
            "backup": (j.get("hashes") or {}).get("backup"),
            "modified": modified_hash if modified_hash else sha256_file(path),
        },
    })
    ledger["files"][fname] = entry
    save_ledger(ledger_path, ledger)
    j["state"] = "COMMITTED"
    if modified_hash:
        j.setdefault("hashes", {})["modified"] = modified_hash
    write_journal(world_arg, j)


def _recover_restore(world_arg, j):
    if j.get("state") in ("ABORTED", "SUSPECT"):
        return j.get("txid")
    txid = j["txid"]
    fname = j["file"]
    data_dir = playerdata_dir(world_arg)
    broot = backup_root(world_arg)
    path = os.path.join(data_dir, fname)
    ledger_path = os.path.join(broot, LEDGER_NAME)

    try:
        import bigtp_nbt as nbt
        root_name, root_node = nbt.load(path)
        persisted = nbt.player_persisted(root_node)
        authority, mirror = nbt.read_tp(persisted) if persisted is not None else (None, None)
    except Exception as e:
        j["state"] = "SUSPECT"
        j["reason"] = "erro ao ler playerdata: %s" % e
        write_journal(world_arg, j)
        return txid

    excess = j.get("excess", 0)
    balance_before = j.get("balance_before")
    balance_after = j.get("balance_after")

    # se ja esta no estado restaurado (authority == balance_after) -> commit
    if balance_after is not None and authority == balance_after:
        _commit_restore(world_arg, j, path)
        return txid

    # se authority ainda nao tem o excesso (balance_before) -> re-aplica
    if balance_before is not None and authority == balance_before:
        try:
            new_balance = authority + excess
            if new_balance > 9223372036854775807:
                new_balance = 9223372036854775807
            persisted["jrmcTpL"] = (4, new_balance)  # TAG_LONG=4
            persisted["jrmcTpint"] = (3, min(new_balance, 2147483647))
            nbt.atomic_save(path, root_name, root_node)
            rn2, rn2node = nbt.load(path)
            p2 = nbt.player_persisted(rn2node)
            a2, _ = nbt.read_tp(p2)
            if a2 == new_balance:
                j["balance_after"] = new_balance
                _commit_restore(world_arg, j, path)
                return txid
            raise InconsistentState("verificacao pos-restauracao falhou")
        except Exception as e:
            j["state"] = "ABORTED"
            j["reason"] = "falha ao re-aplicar restore: %s" % e
            write_journal(world_arg, j)
            return txid

    j["state"] = "SUSPECT"
    j["reason"] = "playerdata divergente (authority=%r)" % (authority,)
    write_journal(world_arg, j)
    return txid


def verify_world(world_arg):
    """Auditoria somente leitura do estado de rollback de um mundo.

    Retorna (ok, issues) onde issues e uma lista de strings descrevendo
    problemas encontrados. Nao modifica nada.
    """
    issues = []
    # lock
    lp = lock_path(world_arg)
    if os.path.isfile(lp):
        try:
            with open(lp) as f:
                lines = f.read().splitlines()
            pid = lines[0].strip() if lines else ""
            alive = _pid_alive(pid)
            if alive is True:
                issues.append("lock ativo (pid=%s vivo)" % pid)
            elif alive is False:
                issues.append("lock orfao (pid=%s morto) - removivel" % pid)
            else:
                issues.append("lock com proprietario desconhecido (pid=%r)" % pid)
        except Exception as e:
            issues.append("erro ao ler lock: %s" % e)

    broot = backup_root(world_arg)
    ledger_path = os.path.join(broot, LEDGER_NAME)
    ledger = None
    if os.path.isfile(ledger_path):
        try:
            ledger = load_ledger(ledger_path)
        except Exception as e:
            issues.append("ledger invalido: %s" % e)
            ledger = None
    else:
        # sem ledger pode ser ok se nunca preparado; apenas informativo
        pass

    # journals
    journals = []
    try:
        journals = list_journals(world_arg)
    except Exception as e:
        issues.append("erro ao listar journals: %s" % e)
    suspect_js = [j for j in journals if j.get("state") == "SUSPECT"]
    pending_js = [j for j in journals if j.get("state") not in ("COMMITTED",)]
    if suspect_js:
        issues.append("%d journal(s) SUSPECT: %s" % (len(suspect_js),
                      ", ".join(j.get("txid", "?")[:8] for j in suspect_js)))
    if pending_js:
        issues.append("%d journal(s) nao-COMMITTED: %s" % (len(pending_js),
                      ", ".join("%s/%s" % (j.get("op"), j.get("state")) for j in pending_js)))

    # ledger entries
    if ledger is not None:
        for name, entry in (ledger.get("files") or {}).items():
            if not isinstance(entry, dict):
                issues.append("entrada invalida no ledger: %s" % name)
                continue
            if entry.get("state") == "SUSPECT":
                issues.append("ledger SUSPECT: %s" % name)
            # backup existence + hash
            backup_path = os.path.join(broot, name)
            if entry.get("prepared") and not os.path.isfile(backup_path):
                issues.append("backup ausente para %s" % name)
            recorded = (entry.get("hashes") or {}).get("backup")
            if recorded and os.path.isfile(backup_path):
                try:
                    if sha256_file(backup_path) != recorded:
                        issues.append("hash do backup divergente: %s" % name)
                except Exception as e:
                    issues.append("erro ao hashear backup %s: %s" % (name, e))
            # required fields
            for fld in ("txid", "state"):
                if fld not in entry:
                    issues.append("entrada %s sem campo %s" % (name, fld))

    # playerdata structural validity
    try:
        pdata = playerdata_dir(world_arg)
    except Exception as e:
        issues.append(str(e))
        pdata = None
    if pdata and os.path.isdir(pdata):
        for fn in sorted(os.listdir(pdata)):
            if not fn.endswith(".dat"):
                continue
            path = os.path.join(pdata, fn)
            try:
                import bigtp_nbt as _nbt
                _rn, _node = _nbt.load(path)
                _pp = _nbt.player_persisted(_node)
                if _pp is None:
                    issues.append("playerdata sem ForgeData/PlayerPersisted: %s" % fn)
            except Exception as e:
                issues.append("playerdata ilegivel %s: %s" % (fn, e))

    # schema probe: TP fields present?
    schema_issues = schema_probe(world_arg)
    issues.extend(schema_issues)

    return (len(issues) == 0, issues)


def status_world(world_arg):
    """Resumo do estado de rollback de um mundo (somente leitura)."""
    broot = backup_root(world_arg)
    ledger_path = os.path.join(broot, LEDGER_NAME)
    ledger = None
    try:
        if os.path.isfile(ledger_path):
            ledger = load_ledger(ledger_path)
    except Exception:
        ledger = None
    journals = []
    try:
        journals = list_journals(world_arg)
    except Exception:
        journals = []
    counts = {"PREPARED": 0, "COMMITTED": 0, "ABORTED": 0, "SUSPECT": 0, "UNKNOWN": 0}
    files = []
    if ledger is not None:
        for name, entry in sorted((ledger.get("files") or {}).items()):
            st = entry.get("state", "UNKNOWN")
            counts[st] = counts.get(st, 0) + 1
            files.append({
                "name": name,
                "state": st,
                "prepared": bool(entry.get("prepared")),
                "restored": bool(entry.get("restored")),
                "excess": entry.get("excess"),
            })
    pending = [j for j in journals if j.get("state") != "COMMITTED"]
    suspect_files = [f["name"] for f in files if f["state"] == "SUSPECT"]
    return {
        "world": os.path.abspath(world_arg),
        "backup_root": broot,
        "ledger_exists": os.path.isfile(ledger_path),
        "counts": counts,
        "files": files,
        "journals_total": len(journals),
        "journals_pending": len(pending),
        "suspect_files": suspect_files,
        "lock_exists": os.path.isfile(lock_path(world_arg)),
    }


def explain_tx(world_arg, txid):
    """Explica uma transacao (journal) em texto legivel. Somente leitura."""
    # procura journal direto
    j = read_journal(world_arg, txid)
    if j is None:
        # busca por txid em todos os journals
        for cand in list_journals(world_arg):
            if cand.get("txid") == txid:
                j = cand
                break
    lines = []
    if j is None:
        lines.append("journal nao encontrado para txid=%s" % txid)
        # tenta no ledger
        broot = backup_root(world_arg)
        ledger_path = os.path.join(broot, LEDGER_NAME)
        if os.path.isfile(ledger_path):
            try:
                ledger = load_ledger(ledger_path)
                for name, entry in (ledger.get("files") or {}).items():
                    if entry.get("txid") == txid or entry.get("txid_restore") == txid or entry.get("txid_prepare") == txid:
                        lines.append("ledger entry %s: %s" % (name, json.dumps(entry, indent=2)))
            except Exception as e:
                lines.append("erro ao ler ledger: %s" % e)
        return "\n".join(lines)
    lines.append("txid: %s" % j.get("txid"))
    lines.append("op: %s" % j.get("op"))
    lines.append("file: %s" % j.get("file"))
    lines.append("state: %s" % j.get("state"))
    if j.get("reason"):
        lines.append("reason: %s" % j.get("reason"))
    if j.get("created_at"):
        lines.append("created_at: %s" % j.get("created_at"))
    if j.get("updated_at"):
        lines.append("updated_at: %s" % j.get("updated_at"))
    if j.get("committed_at"):
        lines.append("committed_at: %s" % j.get("committed_at"))
    for k in ("txid_prepare", "excess", "balance_before", "balance_after",
              "mirror_before", "mirror_after", "authority_before"):
        if k in j and j.get(k) is not None:
            lines.append("%s: %s" % (k, j.get(k)))
    if j.get("hashes"):
        lines.append("hashes:")
        for hk, hv in (j.get("hashes") or {}).items():
            lines.append("  %s: %s" % (hk, hv))
    return "\n".join(lines)


def schema_probe(world_arg):
    """Detecta incompatibilidade de esquema NBT (campos TP ausentes/renomeados).

    Retorna lista de issues (vazia se ok).
    """
    issues = []
    try:
        pdata = playerdata_dir(world_arg)
    except Exception as e:
        return [str(e)]
    if not os.path.isdir(pdata):
        return issues
    for fn in sorted(os.listdir(pdata)):
        if not fn.endswith(".dat"):
            continue
        path = os.path.join(pdata, fn)
        try:
            import bigtp_nbt as _nbt
            _rn, _node = _nbt.load(path)
            _pp = _nbt.player_persisted(_node)
            if _pp is None:
                issues.append("%s: ForgeData/PlayerPersisted ausente" % fn)
                continue
            has_authority = "jrmcTpL" in _pp
            has_mirror = "jrmcTpint" in _pp
            if not has_authority and not has_mirror:
                issues.append("%s: nenhum campo de TP (jrmcTpL/jrmcTpint) encontrado - possivel renomeacao de esquema" % fn)
            # type checks
            if has_mirror:
                node = _pp.get("jrmcTpint")
                if not (isinstance(node, tuple) and node[0] == 3):
                    issues.append("%s: jrmcTpint com tipo inesperado: %r" % (fn, node))
            if has_authority:
                node = _pp.get("jrmcTpL")
                if not (isinstance(node, tuple) and node[0] == 4):
                    issues.append("%s: jrmcTpL com tipo inesperado: %r" % (fn, node))
        except Exception as e:
            issues.append("%s: erro ao ler NBT: %s" % (fn, e))
    return issues


def export_backup(world_arg, dest):
    """Exporta o diretorio de backup para `dest` com manifesto de hashes."""
    import shutil
    broot = backup_root(world_arg)
    if not os.path.isdir(broot):
        raise RollbackError("backup inexistente: %s" % broot)
    os.makedirs(dest, exist_ok=True)
    # copia conteudo
    for item in os.listdir(broot):
        src = os.path.join(broot, item)
        dst = os.path.join(dest, item)
        if os.path.isdir(src):
            if os.path.exists(dst):
                shutil.rmtree(dst)
            shutil.copytree(src, dst)
        else:
            shutil.copy2(src, dst)
    # manifesto
    manifest = {"world": os.path.abspath(world_arg),
                "exported_at": time.strftime("%Y-%m-%dT%H:%M:%S"),
                "files": {}}
    for root, _, files in os.walk(dest):
        for f in files:
            if f == "manifest.json":
                continue
            fp = os.path.join(root, f)
            rel = os.path.relpath(fp, dest)
            manifest["files"][rel] = sha256_file(fp)
    atomic_write_text(os.path.join(dest, "manifest.json"),
                      json.dumps(manifest, indent=2, sort_keys=True) + "\n")
    return manifest


def _commit_restore(world_arg, j, path):
    broot = backup_root(world_arg)
    ledger_path = os.path.join(broot, LEDGER_NAME)
    ledger = load_ledger(ledger_path)
    fname = j["file"]
    entry = ledger["files"].get(fname, {})
    entry["restored"] = True
    entry["restored_at"] = entry.get("restored_at") or time.strftime("%Y-%m-%dT%H:%M:%S")
    entry["state"] = "COMMITTED"
    entry["txid_restore"] = j["txid"]
    ledger["files"][fname] = entry
    save_ledger(ledger_path, ledger)
    j["state"] = "COMMITTED"
    write_journal(world_arg, j)
