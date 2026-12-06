import os
import shutil
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import bigtp_journal as jn
import bigtp_nbt as nbt
import rollback_prepare as rp
import rollback_restore as rr

INT_MAX = nbt.INT_MAX
LONG_MAX = nbt.LONG_MAX


def make_world(tmp, authority=2996220978, mirror=2147483647, name="player.dat"):
    wdir = os.path.join(tmp, "world")
    pdata = os.path.join(wdir, "playerdata")
    os.makedirs(pdata, exist_ok=True)
    path = os.path.join(pdata, name)
    persisted = {
        "jrmcTpL": (nbt.TAG_LONG, authority),
        "jrmcTpint": (nbt.TAG_INT, mirror),
    }
    forge = {"PlayerPersisted": (nbt.TAG_COMPOUND, persisted)}
    root = {"ForgeData": (nbt.TAG_COMPOUND, forge)}
    nbt.atomic_save(path, "", (nbt.TAG_COMPOUND, root))
    return wdir, path, name


def read_tp(path):
    rn, node = nbt.load(path)
    pp = nbt.player_persisted(node)
    return nbt.read_tp(pp)


def sha256(p):
    return jn.sha256_file(p)


def snapshot_dir(d):
    out = {}
    for root, _, files in os.walk(d):
        for f in files:
            fp = os.path.join(root, f)
            rel = os.path.relpath(fp, d)
            out[rel] = (sha256(fp), os.path.getsize(fp))
    return out


class Base(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="rbtest_")
        self.world, self.path, self.name = make_world(self.tmp)
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)


# ---------- Basic ----------

class TestBasic(Base):
    def test_prepare_restore_roundtrip(self):
        rp.prepare_world(self.world)
        a, m = read_tp(self.path)
        self.assertIsNone(a)
        self.assertEqual(m, INT_MAX)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        e = ledger["files"][self.name]
        self.assertEqual(e["state"], "COMMITTED")
        self.assertEqual(e["excess"], 2996220978 - INT_MAX)
        self.assertEqual(e["hashes"]["original"], sha256(os.path.join(jn.backup_root(self.world), self.name)))
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        self.assertEqual(a, 2996220978)
        self.assertEqual(m, INT_MAX)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertTrue(ledger["files"][self.name].get("restored"))

    def test_prepare_idempotent(self):
        rp.prepare_world(self.world)
        a1, m1 = read_tp(self.path)
        rp.prepare_world(self.world)
        a2, m2 = read_tp(self.path)
        self.assertEqual((a1, m1), (a2, m2))
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertEqual(len(ledger["files"]), 1)

    def test_restore_idempotent(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        a1, m1 = read_tp(self.path)
        rr.restore_world(self.world)
        a2, m2 = read_tp(self.path)
        self.assertEqual((a1, m1), (a2, m2))

    def test_tp_above_int_max_preserved_after_restore(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        a, _ = read_tp(self.path)
        self.assertEqual(a, 2996220978)

    def test_tp_low_value_no_excess(self):
        shutil.rmtree(self.tmp, ignore_errors=True)
        self.tmp = tempfile.mkdtemp(prefix="rbtest_")
        self.world, self.path, self.name = make_world(self.tmp, authority=1000, mirror=1000)
        rp.prepare_world(self.world)
        a, m = read_tp(self.path)
        self.assertIsNone(a)
        self.assertEqual(m, 1000)
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        self.assertEqual(a, 1000)

    def test_restore_refuses_authority_present(self):
        # prepare then manually re-add authority (simulate tampering) -> restore must refuse
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        # now tamper: remove restored flag and re-run restore on an already-restored file
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger = jn.load_ledger(ledger_path)
        ledger["files"][self.name]["restored"] = False
        jn.save_ledger(ledger_path, ledger)
        with self.assertRaises(jn.InconsistentState):
            rr.restore_world(self.world)

    def test_second_sum_impossible(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        # try to restore again: must be no-op, balance unchanged
        a0, _ = read_tp(self.path)
        rr.restore_world(self.world)
        a1, _ = read_tp(self.path)
        self.assertEqual(a0, a1)
        self.assertEqual(a0, 2996220978)


# ---------- Legitimate stock-window changes ----------

class TestLegitimateStockChanges(Base):
    def test_restore_after_legitimate_gain(self):
        rp.prepare_world(self.world)
        excess = 2996220978 - INT_MAX
        # simulacao de ganho de TP durante janela stock (mirror sobe, mas < INT_MAX)
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        new_mirror = 2000000000
        pp["jrmcTpint"] = (nbt.TAG_INT, new_mirror)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        expected = new_mirror + excess
        if expected > LONG_MAX:
            expected = LONG_MAX
        self.assertEqual(a, expected)
        self.assertEqual(m, min(expected, INT_MAX))

    def test_restore_after_legitimate_spend(self):
        rp.prepare_world(self.world)
        excess = 2996220978 - INT_MAX
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        new_mirror = 1000000
        pp["jrmcTpint"] = (nbt.TAG_INT, new_mirror)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        expected = new_mirror + excess
        if expected > LONG_MAX:
            expected = LONG_MAX
        self.assertEqual(a, expected)
        self.assertEqual(m, min(expected, INT_MAX))

    def test_restore_preserves_other_fields(self):
        rp.prepare_world(self.world)
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpint"] = (nbt.TAG_INT, 1500000000)
        pp["playerName"] = (nbt.TAG_STRING, "Steve")
        pp["xp"] = (nbt.TAG_INT, 42)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        rn2, node2 = nbt.load(self.path)
        pp2 = nbt.player_persisted(node2)
        self.assertEqual(pp2.get("playerName"), (nbt.TAG_STRING, "Steve"))
        self.assertEqual(pp2.get("xp"), (nbt.TAG_INT, 42))
        a, m = nbt.read_tp(pp2)
        self.assertIsNotNone(a)

    def test_restore_after_gain_then_second_run_no_duplication(self):
        rp.prepare_world(self.world)
        excess = 2996220978 - INT_MAX
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpint"] = (nbt.TAG_INT, 1800000000)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        a1, _ = read_tp(self.path)
        # second restore must be no-op
        rr.restore_world(self.world)
        a2, _ = read_tp(self.path)
        self.assertEqual(a1, a2)

    def test_restore_refuses_authority_present_after_tamper(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        # re-add authority manually (simulate duplication attempt) -> refuse
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        # remove restored flag
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger = jn.load_ledger(ledger_path)
        ledger["files"][self.name]["restored"] = False
        jn.save_ledger(ledger_path, ledger)
        with self.assertRaises(jn.InconsistentState):
            rr.restore_world(self.world)

# ---------- Crash recovery ----------

class TestCrashRecovery(Base):
    def _inject(self, stage, fn):
        jn.set_fault_stage(stage)
        try:
            fn()
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)

    def _assert_consistent_after_recovery(self):
        jn.recover_pending(self.world)
        # re-run to ensure idempotent completion
        rp.prepare_world(self.world)

    def test_recovery_after_backup(self):
        self._inject("after_backup", lambda: rp.prepare_world(self.world))
        a, m = read_tp(self.path)
        # nbt untouched (authority still present)
        self.assertIsNotNone(a)
        self._assert_consistent_after_recovery()
        a2, m2 = read_tp(self.path)
        self.assertIsNone(a2)
        self.assertEqual(m2, INT_MAX)

    def test_recovery_after_journal_prepared(self):
        self._inject("after_journal_prepared", lambda: rp.prepare_world(self.world))
        a, m = read_tp(self.path)
        self.assertIsNotNone(a)
        self._assert_consistent_after_recovery()
        a2, m2 = read_tp(self.path)
        self.assertIsNone(a2)
        self.assertEqual(m2, INT_MAX)

    def test_recovery_after_nbt_write(self):
        self._inject("after_nbt_write", lambda: rp.prepare_world(self.world))
        self._assert_consistent_after_recovery()
        a2, m2 = read_tp(self.path)
        self.assertIsNone(a2)
        self.assertEqual(m2, INT_MAX)

    def test_recovery_after_nbt_verify(self):
        self._inject("after_nbt_verify", lambda: rp.prepare_world(self.world))
        self._assert_consistent_after_recovery()
        a2, m2 = read_tp(self.path)
        self.assertIsNone(a2)
        self.assertEqual(m2, INT_MAX)

    def test_recovery_after_ledger_commit(self):
        self._inject("after_ledger_commit", lambda: rp.prepare_world(self.world))
        # nbt already prepared; recovery completes ledger/journal
        jn.recover_pending(self.world)
        a, m = read_tp(self.path)
        self.assertIsNone(a)
        self.assertEqual(m, INT_MAX)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertEqual(ledger["files"][self.name]["state"], "COMMITTED")
        # journal committed
        j = [x for x in jn.list_journals(self.world) if x.get("op") == "prepare"][0]
        self.assertEqual(j["state"], "COMMITTED")
        # second prepare is no-op
        rp.prepare_world(self.world)
        a2, m2 = read_tp(self.path)
        self.assertEqual((a2, m2), (None, INT_MAX))

    def test_no_duplicate_deduction_after_recovery(self):
        self._inject("after_nbt_write", lambda: rp.prepare_world(self.world))
        rp.prepare_world(self.world)
        a, m = read_tp(self.path)
        self.assertIsNone(a)
        self.assertEqual(m, INT_MAX)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertEqual(len(ledger["files"]), 1)
        self.assertEqual(ledger["files"][self.name]["excess"], 2996220978 - INT_MAX)

    def test_restore_recovery_after_journal_prepared(self):
        rp.prepare_world(self.world)
        self._inject("after_journal_prepared", lambda: rr.restore_world(self.world))
        jn.recover_pending(self.world)
        # re-run restore
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        self.assertEqual(a, 2996220978)

    def test_restore_recovery_after_nbt_write(self):
        rp.prepare_world(self.world)
        self._inject("after_nbt_write", lambda: rr.restore_world(self.world))
        jn.recover_pending(self.world)
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        self.assertEqual(a, 2996220978)

    def test_restore_recovery_after_nbt_verify(self):
        rp.prepare_world(self.world)
        self._inject("after_nbt_verify", lambda: rr.restore_world(self.world))
        jn.recover_pending(self.world)
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        self.assertEqual(a, 2996220978)

    def test_restore_recovery_after_ledger_commit(self):
        rp.prepare_world(self.world)
        self._inject("after_ledger_commit", lambda: rr.restore_world(self.world))
        jn.recover_pending(self.world)
        a, m = read_tp(self.path)
        self.assertEqual(a, 2996220978)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertTrue(ledger["files"][self.name].get("restored"))
        rr.restore_world(self.world)  # idempotent
        a2, m2 = read_tp(self.path)
        self.assertEqual((a2, m2), (a, m))

    def test_restore_excess_zero_interrupted_after_nbt_write(self):
        shutil.rmtree(self.tmp, ignore_errors=True)
        self.tmp = tempfile.mkdtemp(prefix="rbtest_")
        self.world, self.path, self.name = make_world(self.tmp, authority=1000, mirror=1000)
        rp.prepare_world(self.world)
        # inject fault during restore after nbt write
        self._inject("after_nbt_write", lambda: rr.restore_world(self.world))
        jn.recover_pending(self.world)
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        self.assertEqual(a, 1000)
        self.assertEqual(m, 1000)


# ---------- Integrity ----------

class TestIntegrity(Base):
    def test_ledger_corruption_detected(self):
        rp.prepare_world(self.world)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        with open(ledger_path, "w") as f:
            f.write("{not json")
        with self.assertRaises(Exception):
            rr.restore_world(self.world)

    def test_backup_hash_mismatch(self):
        rp.prepare_world(self.world)
        backup_path = os.path.join(jn.backup_root(self.world), self.name)
        # revert NBT to original state (from backup) so prepare actually runs
        shutil.copy2(backup_path, self.path)
        # tamper backup so its hash diverges from the recorded original
        with open(backup_path, "ab") as f:
            f.write(b"\x00")
        with self.assertRaises(jn.InconsistentState):
            rp.prepare_world(self.world)

    def test_legitimate_mirror_change_not_suspect(self):
        rp.prepare_world(self.world)
        # altera o playerdata externamente de forma legitima (ganho de TP no stock)
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpint"] = (nbt.TAG_INT, 12345)
        # outro campo legitimo
        pp["someOtherField"] = (nbt.TAG_INT, 99)
        nbt.atomic_save(self.path, rn, node)
        # recupera: nao deve marcar SUSPECT
        treated = jn.recover_pending(self.world)
        # journal deve permanecer COMMITTED
        journals = jn.list_journals(self.world)
        prep_journals = [j for j in journals if j.get("op") == "prepare"]
        self.assertTrue(all(j.get("state") != "SUSPECT" for j in prep_journals),
                        "journal marcado SUSPECT indevidamente apos alteracao legitima")
        # NBT intacto: mirror preservado, sem autoridade introduzida, campo extra preservado
        rn2, node2 = nbt.load(self.path)
        pp2 = nbt.player_persisted(node2)
        a2, m2 = nbt.read_tp(pp2)
        self.assertIsNone(a2, "autoridade LONG nao deve aparecer")
        self.assertEqual(m2, 12345, "mirror legitimo deve ser preservado")
        self.assertEqual(pp2.get("someOtherField"), (nbt.TAG_INT, 99), "campo extra deve ser preservado")
        # ledger continua COMMITTED
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        entry = ledger["files"].get(self.name, {})
        self.assertEqual(entry.get("state"), "COMMITTED")

    def test_structural_invalid_authority_suspect(self):
        rp.prepare_world(self.world)
        # reintroduz autoridade LONG durante janela stock (estado estruturalmente invalido)
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpL"] = (nbt.TAG_LONG, 999)
        nbt.atomic_save(self.path, rn, node)
        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        journals = jn.list_journals(self.world)
        prep_journals = [j for j in journals if j.get("op") == "prepare"]
        self.assertTrue(any(j.get("state") == "SUSPECT" for j in prep_journals),
                        "nenhum journal SUSPECT apos autoridade LONG inesperada")
        # NBT nao alterado indevidamente
        rn2, node2 = nbt.load(self.path)
        pp2 = nbt.player_persisted(node2)
        a2, m2 = nbt.read_tp(pp2)
        self.assertEqual(a2, 999)

    def test_corrupted_nbt_suspect(self):
        rp.prepare_world(self.world)
        # corrompe o NBT
        with open(self.path, "wb") as f:
            f.write(b"garbage not gzip")
        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        journals = jn.list_journals(self.world)
        prep_journals = [j for j in journals if j.get("op") == "prepare"]
        self.assertTrue(any(j.get("state") == "SUSPECT" for j in prep_journals),
                        "nenhum journal SUSPECT apos NBT corrompido")

    def test_concurrency_lock(self):
        lk = jn.acquire_lock(self.world)
        try:
            lk2 = jn.Lock(jn.lock_path(self.world))
            with self.assertRaises(jn.RollbackError):
                lk2.acquire(timeout=0.5)
        finally:
            lk.release()

    def test_lock_not_removed_by_age_alone(self):
        # acquire lock, set old mtime, verify another acquire does not remove it
        lk = jn.acquire_lock(self.world)
        try:
            os.utime(jn.lock_path(self.world), (0, 0))
            lk2 = jn.Lock(jn.lock_path(self.world))
            with self.assertRaises(jn.RollbackError):
                lk2.acquire(timeout=0.5)
            # lock file still exists
            self.assertTrue(os.path.isfile(jn.lock_path(self.world)))
        finally:
            lk.release()

    def test_lock_removed_when_owner_dead(self):
        # create a lock file with a dead PID
        lock_path = jn.lock_path(self.world)
        os.makedirs(jn.backup_root(self.world), exist_ok=True)
        with open(lock_path, "w") as f:
            f.write("999999\ndeadtoken\n")
        os.utime(lock_path, (0, 0))
        lk = jn.Lock(lock_path)
        # should remove and acquire
        lk.acquire(timeout=2.0)
        self.assertTrue(os.path.isfile(lock_path))
        lk.release()

    def test_old_ledger_migration(self):
        broot = jn.backup_root(self.world)
        os.makedirs(broot, exist_ok=True)
        old = {"files": {self.name: {"prepared": True, "excess": 5, "mirror_after": 10}}}
        import json
        with open(os.path.join(broot, jn.LEDGER_NAME), "w") as f:
            f.write(json.dumps(old))
        jn.migrate_old_ledger(self.world)
        ledger = jn.load_ledger(os.path.join(broot, jn.LEDGER_NAME))
        e = ledger["files"][self.name]
        self.assertIsNotNone(e.get("txid"))
        self.assertEqual(e.get("state"), "PREPARED")
        self.assertEqual(ledger.get("schema_version"), jn.SCHEMA_VERSION)

    def test_backup_old_without_hash_blocked(self):
        # prepare first to create backup+ledger with hashes
        rp.prepare_world(self.world)
        # simulate old backup: remove hashes from ledger entry
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger = jn.load_ledger(ledger_path)
        ledger["files"][self.name]["hashes"] = {}
        jn.save_ledger(ledger_path, ledger)
        # restore backup to original state (re-prepare scenario): revert nbt to original
        backup_path = os.path.join(jn.backup_root(self.world), self.name)
        shutil.copy2(backup_path, self.path)
        # now prepare should accept because backup == current (old backup trusted)
        # but if we tamper current, it should block
        with open(self.path, "ab") as f:
            f.write(b"\x00")
        with self.assertRaises(jn.InconsistentState):
            rp.prepare_world(self.world)

    def test_dry_run_does_not_modify(self):
        before = snapshot_dir(self.world)
        # also hash the whole world dir files
        rp.prepare_world(self.world, dry_run=True)
        after = snapshot_dir(self.world)
        self.assertEqual(before, after)

    def test_dry_run_detects_pending_transaction(self):
        # create a pending journal manually
        broot = jn.backup_root(self.world)
        os.makedirs(broot, exist_ok=True)
        txid = "pending-tx-123"
        jentry = {"txid": txid, "op": "prepare", "file": self.name, "state": "PREPARED"}
        os.makedirs(os.path.join(broot, "journal"), exist_ok=True)
        with open(os.path.join(broot, "journal", txid + ".json"), "w") as f:
            import json
            f.write(json.dumps(jentry))
        # capture stdout
        import io, contextlib
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rp.prepare_world(self.world, dry_run=True)
        out = buf.getvalue()
        self.assertIn("transacao pendente", out)

    def test_restore_dry_run_does_not_modify(self):
        rp.prepare_world(self.world)
        before = snapshot_dir(self.world)
        rr.restore_world(self.world, dry_run=True)
        after = snapshot_dir(self.world)
        self.assertEqual(before, after)


class TestNBTTypePreservation(Base):
    def test_types_preserved_roundtrip(self):
        rp.prepare_world(self.world)
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        self.assertNotIn("jrmcTpL", pp)
        self.assertEqual(pp["jrmcTpint"][0], nbt.TAG_INT)


class TestBackupDirect(unittest.TestCase):
    """Testes diretos de _ensure_backup (atingem efetivamente a funcao)."""
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="rbtest_")
        self.world, self.path, self.name = make_world(self.tmp)
        self.broot = jn.backup_root(self.world)
        os.makedirs(self.broot, exist_ok=True)
        self.backup_path = os.path.join(self.broot, self.name)
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_missing_backup_created(self):
        if os.path.exists(self.backup_path):
            os.remove(self.backup_path)
        h = rp._ensure_backup(self.path, self.backup_path, None)
        self.assertTrue(os.path.isfile(self.backup_path))
        self.assertEqual(h, jn.sha256_file(self.backup_path))
        self.assertEqual(h, jn.sha256_file(self.path))

    def test_hash_mismatch_raises(self):
        shutil.copy2(self.path, self.backup_path)
        recorded = "0" * 64
        with self.assertRaises(jn.InconsistentState) as ctx:
            rp._ensure_backup(self.path, self.backup_path, recorded)
        self.assertIn("divergente", str(ctx.exception))

    def test_old_without_hash_matching(self):
        shutil.copy2(self.path, self.backup_path)
        h = rp._ensure_backup(self.path, self.backup_path, None)
        self.assertEqual(h, jn.sha256_file(self.backup_path))

    def test_old_without_hash_divergent(self):
        shutil.copy2(self.path, self.backup_path)
        # tamper current playerdata
        with open(self.path, "ab") as f:
            f.write(b"\x00")
        with self.assertRaises(jn.InconsistentState) as ctx:
            rp._ensure_backup(self.path, self.backup_path, None)
        self.assertIn("sem hash confiavel", str(ctx.exception))

    def test_partial_corrupt_backup(self):
        # backup parcial (truncado)
        with open(self.backup_path, "wb") as f:
            f.write(b"garbage")
        with self.assertRaises(jn.InconsistentState):
            rp._ensure_backup(self.path, self.backup_path, None)


class TestDryRunParent(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="rbtest_")
        self.world, self.path, self.name = make_world(self.tmp)
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def _snapshot_parent(self):
        parent = os.path.dirname(os.path.abspath(self.world))
        out = {}
        for root, dirs, files in os.walk(parent):
            for d in dirs:
                dp = os.path.join(root, d)
                rel = os.path.relpath(dp, parent)
                out["dir:" + rel] = True
            for f in files:
                fp = os.path.join(root, f)
                rel = os.path.relpath(fp, parent)
                out["file:" + rel] = (jn.sha256_file(fp), os.path.getsize(fp))
        return out

    def test_dry_run_no_parent_changes(self):
        # journal/ledger existentes pre-criados
        broot = jn.backup_root(self.world)
        os.makedirs(broot, exist_ok=True)
        os.makedirs(jn.journal_dir(self.world), exist_ok=True)
        # criar um journal pendente
        import json
        txid = "pending-dry"
        with open(os.path.join(jn.journal_dir(self.world), txid + ".json"), "w") as f:
            json.dump({"txid": txid, "op": "prepare", "file": self.name, "state": "PREPARED"}, f)
        jn.save_ledger(os.path.join(broot, jn.LEDGER_NAME), {"schema_version": jn.SCHEMA_VERSION, "files": {}})
        before = self._snapshot_parent()
        # dry-run em ambos scripts
        rp.prepare_world(self.world, dry_run=True)
        rr.restore_world(self.world, dry_run=True)
        after = self._snapshot_parent()
        self.assertEqual(before, after)

    def test_dry_run_missing_backup_dir(self):
        # garantir que broot nao existe
        broot = jn.backup_root(self.world)
        if os.path.exists(broot):
            shutil.rmtree(broot)
        before = self._snapshot_parent()
        rp.prepare_world(self.world, dry_run=True)
        after = self._snapshot_parent()
        self.assertEqual(before, after)
        self.assertFalse(os.path.exists(broot))


class TestAborted(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="rbtest_")
        self.world, self.path, self.name = make_world(self.tmp)
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def _make_prepared_state(self):
        rp.prepare_world(self.world)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        return ledger_path

    def test_prepare_aborted_recovery_skipped(self):
        self._make_prepared_state()
        broot = jn.backup_root(self.world)
        # reverter NBT para original (simula backup restaurado)
        backup_path = os.path.join(broot, self.name)
        shutil.copy2(backup_path, self.path)
        # marcar journal como ABORTED
        journals = jn.list_journals(self.world)
        for j in journals:
            if j.get("op") == "prepare":
                j["state"] = "ABORTED"
                j["reason"] = "teste"
                jn.write_journal(self.world, j)
        # recuperacao repetida nao re-aplica
        before_hash = jn.sha256_file(self.path)
        jn.recover_pending(self.world)
        jn.recover_pending(self.world)
        after_hash = jn.sha256_file(self.path)
        self.assertEqual(before_hash, after_hash)
        # journal continua ABORTED
        journals2 = jn.list_journals(self.world)
        self.assertTrue(any(j.get("state") == "ABORTED" for j in journals2))

    def test_prepare_aborted_manual_rerun(self):
        self._make_prepared_state()
        broot = jn.backup_root(self.world)
        backup_path = os.path.join(broot, self.name)
        shutil.copy2(backup_path, self.path)
        journals = jn.list_journals(self.world)
        for j in journals:
            if j.get("op") == "prepare":
                j["state"] = "ABORTED"
                jn.write_journal(self.world, j)
        # reexecucao manual deve preparar de novo
        rp.prepare_world(self.world)
        a, m = read_tp(self.path)
        self.assertIsNone(a)
        self.assertEqual(m, INT_MAX)

    def test_restore_aborted_recovery_skipped(self):
        self._make_prepared_state()
        rr.restore_world(self.world)
        broot = jn.backup_root(self.world)
        ledger_path = os.path.join(broot, jn.LEDGER_NAME)
        ledger = jn.load_ledger(ledger_path)
        # reverter ledger para nao-restaurado (simula ABORTED)
        ledger["files"][self.name]["restored"] = False
        jn.save_ledger(ledger_path, ledger)
        # reverter NBT para estado preparado
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        # path currently restored (authority present); revert to prepared: remove authority
        pp = nbt.player_persisted(node)
        pp.pop("jrmcTpL", None)
        pp["jrmcTpint"] = (nbt.TAG_INT, INT_MAX)
        nbt.atomic_save(self.path, rn, node)
        # marcar um journal de restore como ABORTED
        # criar journal restore ABORTED
        import uuid
        txid = str(uuid.uuid4())
        jentry = {
            "txid": txid, "op": "restore", "file": self.name,
            "state": "ABORTED", "excess": 848737331,
            "balance_before": INT_MAX, "balance_after": 2996220978,
        }
        jn.write_journal(self.world, jentry)
        before = jn.sha256_file(self.path)
        jn.recover_pending(self.world)
        jn.recover_pending(self.world)
        after = jn.sha256_file(self.path)
        self.assertEqual(before, after)

    def test_restore_aborted_manual_rerun(self):
        self._make_prepared_state()
        # prepared state NBT (no authority)
        a, m = read_tp(self.path)
        self.assertIsNone(a)
        # reexecucao de restore deve funcionar
        rr.restore_world(self.world)
        a2, m2 = read_tp(self.path)
        self.assertEqual(a2, 2996220978)



# ---------- Mirror (jrmcTpint) validation on restore ----------

class TestMirrorValidation(Base):
    """Validacao estrutural do espelho INT (jrmcTpint) antes da restauracao."""

    def _prepare_and_tamper(self, mirror_node):
        """Prepara e substitui o jrmcTpint pelo node fornecido (ou remove se None)."""
        rp.prepare_world(self.world)
        import bigtp_nbt as nbt
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        if mirror_node is None:
            pp.pop("jrmcTpint", None)
        else:
            pp["jrmcTpint"] = mirror_node
        nbt.atomic_save(self.path, rn, node)
        before_hash = jn.sha256_file(self.path)
        return before_hash

    def test_mirror_absent_raises_suspect(self):
        before = self._prepare_and_tamper(None)
        with self.assertRaises(jn.SuspectState):
            rr.restore_world(self.world)
        # NBT inalterado
        self.assertEqual(jn.sha256_file(self.path), before)
        # sem autoridade introduzida
        a, m = read_tp(self.path)
        self.assertIsNone(a)
        # transacao marcada SUSPECT
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertEqual(ledger["files"][self.name].get("state"), "SUSPECT")

    def test_mirror_tag_long_raises_suspect(self):
        import bigtp_nbt as nbt
        before = self._prepare_and_tamper((nbt.TAG_LONG, 123))
        with self.assertRaises(jn.SuspectState):
            rr.restore_world(self.world)
        self.assertEqual(jn.sha256_file(self.path), before)
        a, _ = read_tp(self.path)
        self.assertIsNone(a)

    def test_mirror_tag_string_raises_suspect(self):
        import bigtp_nbt as nbt
        before = self._prepare_and_tamper((nbt.TAG_STRING, "x"))
        with self.assertRaises(jn.SuspectState):
            rr.restore_world(self.world)
        self.assertEqual(jn.sha256_file(self.path), before)
        a, _ = read_tp(self.path)
        self.assertIsNone(a)

    def test_mirror_negative_raises_suspect(self):
        import bigtp_nbt as nbt
        before = self._prepare_and_tamper((nbt.TAG_INT, -5))
        with self.assertRaises(jn.SuspectState):
            rr.restore_world(self.world)
        self.assertEqual(jn.sha256_file(self.path), before)
        a, _ = read_tp(self.path)
        self.assertIsNone(a)

    def test_mirror_valid_after_gain_restores(self):
        import bigtp_nbt as nbt
        rp.prepare_world(self.world)
        excess = 2996220978 - INT_MAX
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        new_mirror = 2000000000
        pp["jrmcTpint"] = (nbt.TAG_INT, new_mirror)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        expected = new_mirror + excess
        if expected > LONG_MAX:
            expected = LONG_MAX
        self.assertEqual(a, expected)
        self.assertEqual(m, min(expected, INT_MAX))

    def test_mirror_valid_after_spend_restores(self):
        import bigtp_nbt as nbt
        rp.prepare_world(self.world)
        excess = 2996220978 - INT_MAX
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        new_mirror = 1000000
        pp["jrmcTpint"] = (nbt.TAG_INT, new_mirror)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        a, m = read_tp(self.path)
        expected = new_mirror + excess
        if expected > LONG_MAX:
            expected = LONG_MAX
        self.assertEqual(a, expected)
        self.assertEqual(m, min(expected, INT_MAX))

    def test_invalid_cases_do_not_change_nbt_or_partial_tp(self):
        # caso ausente: nenhum TP devolvido parcialmente (sem autoridade LONG)
        import bigtp_nbt as nbt
        before = self._prepare_and_tamper(None)
        try:
            rr.restore_world(self.world)
        except jn.SuspectState:
            pass
        a, m = read_tp(self.path)
        self.assertIsNone(a, "nenhuma autoridade LONG deve ser introduzida")
        self.assertEqual(jn.sha256_file(self.path), before)
        # ledger segue SUSPECT (nao COMMITTED)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertNotEqual(ledger["files"][self.name].get("state"), "COMMITTED")

    def test_valid_restore_no_duplication(self):
        import bigtp_nbt as nbt
        rp.prepare_world(self.world)
        excess = 2996220978 - INT_MAX
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpint"] = (nbt.TAG_INT, 1800000000)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        a1, _ = read_tp(self.path)
        # segunda execucao nao deve duplicar
        rr.restore_world(self.world)
        a2, _ = read_tp(self.path)
        self.assertEqual(a1, a2)



# ---------- Chaos / multi-file harness ----------

class TestChaos(unittest.TestCase):
    """Harness de caos: varios playerdata, falhas aleatorias, verificacao de invariantes."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="chaos_")
        self.world = os.path.join(self.tmp, "world")
        pdata = os.path.join(self.world, "playerdata")
        os.makedirs(pdata, exist_ok=True)
        self.names = ["a.dat", "b.dat", "c.dat"]
        for n in self.names:
            persisted = {"jrmcTpL": (nbt.TAG_LONG, 2996220978),
                          "jrmcTpint": (nbt.TAG_INT, 2147483647)}
            forge = {"PlayerPersisted": (nbt.TAG_COMPOUND, persisted)}
            root = {"ForgeData": (nbt.TAG_COMPOUND, forge)}
            nbt.atomic_save(os.path.join(pdata, n), "", (nbt.TAG_COMPOUND, root))
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_chaos_prepare_restore_all_files(self):
        import random
        random.seed(42)
        rp.prepare_world(self.world)
        # verificar todos preparados
        for n in self.names:
            path = os.path.join(self.world, "playerdata", n)
            a, m = read_tp(path)
            self.assertIsNone(a)
            self.assertEqual(m, INT_MAX)
        # restore
        rr.restore_world(self.world)
        for n in self.names:
            path = os.path.join(self.world, "playerdata", n)
            a, m = read_tp(path)
            self.assertEqual(a, 2996220978)
        # idempotencia: segunda restore nao duplica
        for n in self.names:
            path = os.path.join(self.world, "playerdata", n)
            before = read_tp(path)[0]
            rr.restore_world(self.world)
            after = read_tp(path)[0]
            self.assertEqual(before, after)

    def test_chaos_fault_injection_recovers(self):
        # injeta falha em after_nbt_write no prepare do mundo (3 arquivos)
        # prepara primeiro arquivo manualmente? Em vez disso, injeta e recupera.
        jn.set_fault_stage("after_nbt_write")
        try:
            rp.prepare_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)
        # recover
        jn.recover_pending(self.world)
        rp.prepare_world(self.world)
        for n in self.names:
            path = os.path.join(self.world, "playerdata", n)
            a, m = read_tp(path)
            self.assertIsNone(a)
            self.assertEqual(m, INT_MAX)

    def test_chaos_verify_clean_after_full_cycle(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        ok, issues = jn.verify_world(self.world)
        # pode haver lock orfao? lock liberado. Deve estar ok exceto talvez nada.
        # SUSPECT nao deve existir
        self.assertFalse(any("SUSPECT" in i for i in issues), issues)

    def test_chaos_status_counts(self):
        rp.prepare_world(self.world)
        st = jn.status_world(self.world)
        self.assertEqual(st["counts"].get("COMMITTED"), 3)
        rr.restore_world(self.world)
        st2 = jn.status_world(self.world)
        self.assertEqual(st2["counts"].get("COMMITTED"), 3)

    def test_chaos_explain_tx(self):
        rp.prepare_world(self.world)
        # pega um txid do journal
        js = jn.list_journals(self.world)
        self.assertTrue(len(js) >= 1)
        txid = js[0]["txid"]
        text = jn.explain_tx(self.world, txid)
        self.assertIn(txid, text)
        self.assertIn("state:", text)

    def test_chaos_export_backup(self):
        rp.prepare_world(self.world)
        dest = os.path.join(self.tmp, "export")
        manifest = jn.export_backup(self.world, dest)
        self.assertTrue(os.path.isfile(os.path.join(dest, "manifest.json")))
        # conta arquivos recursivamente no backup original
        broot = jn.backup_root(self.world)
        orig_count = sum(len(fs) for _, _, fs in os.walk(broot))
        self.assertEqual(len(manifest["files"]), orig_count)
        # verify hashes
        for rel, h in manifest["files"].items():
            fp = os.path.join(dest, rel)
            self.assertEqual(jn.sha256_file(fp), h)

    def test_chaos_schema_probe_clean(self):
        issues = jn.schema_probe(self.world)
        self.assertEqual(issues, [])


# ---------- Atomic mid-loop fault injection ----------

class TestAtomicMidLoop(TestChaos):
    """Injecao de falha no meio do loop em modo atomico."""

    def test_atomic_reverts_all_on_midloop_invalid_mirror(self):
        # a.dat e b.dat validos; c.dat invalido (mirror ausente) -> falha no meio
        rp.prepare_world(self.world)
        pdata = os.path.join(self.world, "playerdata")
        # invalida c.dat
        import bigtp_nbt as n
        path_c = os.path.join(pdata, "c.dat")
        rn, node = n.load(path_c)
        pp = n.player_persisted(node)
        pp.pop("jrmcTpint", None)
        n.atomic_save(path_c, rn, node)

        try:
            rr.restore_world(self.world, atomic=True)
        except Exception:
            pass

        # todos os arquivos devem estar revertidos (nenhum restaurado)
        for nm in self.names:
            p = os.path.join(pdata, nm)
            a, m = read_tp(p)
            self.assertIsNone(a, "%s: autoridade presente apos revert" % nm)
        # ledger: nenhum restored=True
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        for nm in self.names:
            e = ledger["files"].get(nm, {})
            self.assertFalse(e.get("restored"), "%s: ledger diz restored" % nm)
            self.assertNotEqual(e.get("state"), "COMMITTED", "%s: ledger COMMITTED" % nm)
        # invariante por arquivo: authority presente <=> restored=True
        self._assert_no_partial_or_mixed(self.world)

    def test_atomic_reverts_completed_on_fault_injection(self):
        # injeta falha em after_nbt_write: dispara no primeiro arquivo processado
        rp.prepare_world(self.world)
        jn.set_fault_stage("after_nbt_write")
        try:
            rr.restore_world(self.world, atomic=True)
        except Exception:
            pass
        jn.set_fault_stage(None)
        # nenhum arquivo deve ter sido restaurado parcialmente
        pdata = os.path.join(self.world, "playerdata")
        for nm in self.names:
            p = os.path.join(pdata, nm)
            a, m = read_tp(p)
            # ou totalmente preparado (sem authority) - fault no primeiro arquivo
            self.assertIsNone(a, "%s: authority presente apos fault" % nm)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        for nm in self.names:
            e = ledger["files"].get(nm, {})
            self.assertFalse(e.get("restored"), "%s: restored=True apos fault" % nm)
        self._assert_no_partial_or_mixed(self.world)

    def _assert_no_partial_or_mixed(self, world):
        pdata = os.path.join(world, "playerdata")
        ledger = jn.load_ledger(os.path.join(jn.backup_root(world), jn.LEDGER_NAME))
        for nm in os.listdir(pdata):
            if not nm.endswith(".dat"):
                continue
            p = os.path.join(pdata, nm)
            a, m = read_tp(p)
            e = ledger["files"].get(nm, {})
            restored = bool(e.get("restored"))
            if a is not None:
                self.assertTrue(restored, "%s: authority presente mas ledger nao restored" % nm)
                self.assertEqual(e.get("state"), "COMMITTED", "%s: authority presente mas state!=COMMITTED" % nm)
            else:
                self.assertFalse(restored, "%s: authority ausente mas ledger restored" % nm)


if __name__ == "__main__":
    unittest.main(verbosity=2)
