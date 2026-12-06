"""Ledger transacional e utilitarios de integridade para o rollback do BigTP.

Fonte de verdade (arquitetura atual):
    O arquivo `ledger.json` (BACKUP_DIRNAME/ledger.json) e a UNICA fonte de
    verdade para transacoes de prepare/restore. Nao existem mais journals
    separados como parte do fluxo operacional. Arquivos antigos em
    `bigtp_rollback_backup/journal/*.json` podem existir por compatibilidade
    historica, mas NAO sao lidos nem atualizados pelo fluxo atual.

Estados de uma transacao:
    PREPARED   - intencao registrada, NBT pode ou nao ter sido alterado
    COMMITTED  - NBT alterado e verificado, ledger atualizado
    ABORTED    - operacao desfeita usando o backup
    SUSPECT    - playerdata divergiu do esperado; requer resolucao manual

Funcoes de journal (write_journal/read_journal/list_journals/_journal_path e
_commit_restore) sao LEGADO: mantidas apenas para compatibilidade historica e
nao participam do fluxo atual. Nao devem ser tratadas como segunda fonte de
verdade. _commit_restore nao e chamado por nenhum fluxo operacional.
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
    """Caminho do diretorio de journals historicos (compatibilidade). Nao e fonte de verdade."""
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
    """LEGADO: caminho do arquivo de journal historico. Nao usado pelo fluxo atual."""
    return os.path.join(journal_dir(world_arg), "%s.json" % txid)


def write_journal(world_arg, entry):
    """LEGADO: grava um journal separado (compatibilidade historica). Nao chamado pelo fluxo atual; o ledger e a fonte de verdade."""
    os.makedirs(journal_dir(world_arg), exist_ok=True)
    entry = dict(entry)
    entry["updated_at"] = time.strftime("%Y-%m-%dT%H:%M:%S")
    atomic_write_text(_journal_path(world_arg, entry["txid"]), json.dumps(entry, indent=2, sort_keys=True) + "\n")


def read_journal(world_arg, txid):
    """LEGADO: le um journal historico. Nao usado pelo fluxo atual."""
    path = _journal_path(world_arg, txid)
    if not os.path.isfile(path):
        return None
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def list_journals(world_arg):
    """LEGADO: lista journals historicos. Nao usado pelo fluxo atual."""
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
    """Atribui txid a entradas antigas sem txid, preservando o ledger (sem journals)."""
    ledger_path = os.path.join(backup_root(world_arg), LEDGER_NAME)
    ledger = load_ledger(ledger_path)
    changed = False
    for name, entry in ledger["files"].items():
        if entry.get("txid"):
            continue
        txid = str(uuid.uuid4())
        entry["txid"] = txid
        if not entry.get("state"):
            entry["state"] = _legacy_state(entry)
        if not entry.get("op"):
            entry["op"] = "prepare" if entry.get("prepared") or entry.get("state") in ("PREPARED", "COMMITTED") else "unknown"
        changed = True
    if changed:
        save_ledger(ledger_path, ledger)
    return ledger


# ---------- recovery ----------

def recover_pending(world_arg):
    """Reconcilia transacoes nao-COMMITTED no arquivo de estado (ledger).

    Sem journals separados: o proprio ledger e a fonte de verdade.
    Retorna lista de txids tratados.
    """
    treated = []
    ledger_path = os.path.join(backup_root(world_arg), LEDGER_NAME)
    try:
        ledger = load_ledger(ledger_path)
    except Exception:
        return treated
    data_dir = None
    try:
        data_dir = playerdata_dir(world_arg)
    except Exception:
        data_dir = None

    changed = False
    for name, entry in list((ledger.get("files") or {}).items()):
        if not isinstance(entry, dict):
            continue
        state = entry.get("state")
        if state not in ("COMMITTED", "PREPARED", "ABORTED", "SUSPECT", None):
            entry["state"] = "SUSPECT"
            entry["reason"] = "estado desconhecido/legado: %r" % state
            ledger["files"][name] = entry
            changed = True
            treated.append(entry.get("txid"))
            continue
        if state == "COMMITTED":
            # check estrutural durante janela stock
            if data_dir is None:
                continue
            path = os.path.join(data_dir, name)
            if not os.path.isfile(path):
                entry["state"] = "SUSPECT"
                entry["reason"] = "playerdata ausente"
                ledger["files"][name] = entry
                changed = True
                treated.append(entry.get("txid"))
                continue
            suspect_reason = None
            try:
                import bigtp_nbt as _nbt
                _rn, _rnode = _nbt.load(path)
                _pp = _nbt.player_persisted(_rnode)
                if _pp is None:
                    suspect_reason = "ForgeData/PlayerPersisted ausente"
                else:
                    _auth, _mirror = _nbt.read_tp(_pp)
                    if _auth is not None and not entry.get("restored"):
                        suspect_reason = "autoridade LONG inesperada (authority=%r)" % (_auth,)
            except Exception as _e:
                suspect_reason = "NBT corrompido: %s" % _e
            if suspect_reason:
                entry["state"] = "SUSPECT"
                entry["reason"] = suspect_reason
                ledger["files"][name] = entry
                changed = True
                treated.append(entry.get("txid"))
            continue
        if state in ("ABORTED", "SUSPECT"):
            treated.append(entry.get("txid"))
            continue
        # PREPARED ou desconhecido: reconciliar com NBT
        if data_dir is None:
            continue
        path = os.path.join(data_dir, name)
        if not os.path.isfile(path):
            entry["state"] = "SUSPECT"
            entry["reason"] = "playerdata ausente"
            ledger["files"][name] = entry
            changed = True
            treated.append(entry.get("txid"))
            continue
        try:
            import bigtp_nbt as _nbt
            _rn, _rnode = _nbt.load(path)
            _pp = _nbt.player_persisted(_rnode)
            if _pp is None:
                raise ValueError("sem persisted")
            _auth, _mirror = _nbt.read_tp(_pp)
        except Exception as _e:
            entry["state"] = "SUSPECT"
            entry["reason"] = "erro ao ler playerdata: %s" % _e
            ledger["files"][name] = entry
            changed = True
            treated.append(entry.get("txid"))
            continue

        op = entry.get("op")
        is_restore = (op == "restore") or ("txid_restore" in entry)

        mirror_after = entry.get("mirror_after")
        authority_before = entry.get("authority_before")
        mirror_before = entry.get("mirror_before")
        excess = entry.get("excess") or 0
        balance_after = entry.get("balance_after")

        INT_MAX_LOCAL = 2147483647

        # ---- RESTORE transaction ----
        if is_restore:
            # Scenario B: NBT ja foi alterado corretamente (authority == balance_after)
            if balance_after is not None and _auth == balance_after:
                if _mirror == min(balance_after, INT_MAX_LOCAL):
                    entry["state"] = "COMMITTED"
                    entry["restored"] = True
                    if not entry.get("restored_at"):
                        import datetime as _dt
                        entry["restored_at"] = _dt.datetime.now().isoformat(timespec="seconds")
                    ledger["files"][name] = entry
                    changed = True
                    treated.append(entry.get("txid"))
                    continue
                entry["state"] = "SUSPECT"
                entry["reason"] = "restore: mirror divergente (authority=%r, mirror=%r)" % (_auth, _mirror)
                ledger["files"][name] = entry
                changed = True
                treated.append(entry.get("txid"))
                continue
            # Scenario A: NBT ainda nao alterado (authority None, mirror == mirror_after)
            if _auth is None and mirror_after is not None and _mirror == mirror_after:
                entry["state"] = "PREPARED"
                ledger["files"][name] = entry
                changed = True
                treated.append(entry.get("txid"))
                continue
            # Scenario C: valor inesperado
            entry["state"] = "SUSPECT"
            entry["reason"] = "restore: playerdata divergente (authority=%r, mirror=%r)" % (_auth, _mirror)
            ledger["files"][name] = entry
            changed = True
            treated.append(entry.get("txid"))
            continue

        # ---- PREPARE transaction (default) ----
        # prepare: NBT ja reflete prepare (sem autoridade, mirror==mirror_after)
        if entry.get("prepared") or state in ("PREPARED",):
            if _auth is None and mirror_after is not None and _mirror == mirror_after:
                entry["state"] = "COMMITTED"
                entry["prepared"] = True
                ledger["files"][name] = entry
                changed = True
                treated.append(entry.get("txid"))
                continue
            # NBT ainda original (autoridade presente, mirror==mirror_before)
            if authority_before is not None and _auth == authority_before and mirror_before is not None and _mirror == mirror_before:
                try:
                    _pp["jrmcTpint"] = (3, mirror_after)
                    _pp.pop("jrmcTpL", None)
                    _pp.pop("jrmcTplong", None)
                    _nbt.atomic_save(path, _rn, _rnode)
                    _rn2, _rn2node = _nbt.load(path)
                    _p2 = _nbt.player_persisted(_rn2node)
                    _a2, _m2 = _nbt.read_tp(_p2)
                    if _a2 is None and _m2 == mirror_after:
                        entry["state"] = "COMMITTED"
                        entry["prepared"] = True
                        ledger["files"][name] = entry
                        changed = True
                        treated.append(entry.get("txid"))
                        continue
                    raise ValueError("verificacao pos-reaplicacao falhou")
                except Exception as _e:
                    backup_path = os.path.join(backup_root(world_arg), name)
                    if os.path.isfile(backup_path):
                        import shutil
                        try:
                            shutil.copy2(backup_path, path)
                        except Exception:
                            pass
                    entry["state"] = "ABORTED"
                    entry["reason"] = "falha ao re-aplicar: %s" % _e
                    ledger["files"][name] = entry
                    changed = True
                    treated.append(entry.get("txid"))
                    continue
            # estado inesperado
            entry["state"] = "SUSPECT"
            entry["reason"] = "playerdata divergente (authority=%r, mirror=%r)" % (_auth, _mirror)
            ledger["files"][name] = entry
            changed = True
            treated.append(entry.get("txid"))
            continue
        treated.append(entry.get("txid"))

    if changed:
        save_ledger(ledger_path, ledger)
    return treated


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

    # journals: compatibilidade historica apenas; nao sao fonte de verdade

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


def _commit_restore(world_arg, j, path):
    """LEGADO: nao chamado por nenhum fluxo operacional. Mantido por compatibilidade; nao cria journals no fluxo atual."""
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
