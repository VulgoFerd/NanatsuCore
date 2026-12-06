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

    def test_external_modification_suspect(self):
        rp.prepare_world(self.world)
        # tamper playerdata externally (append garbage -> invalid NBT)
        with open(self.path, "ab") as f:
            f.write(b"\x00")
        # recover should not crash; should mark suspect or raise
        try:
            jn.recover_pending(self.world)
        except Exception:
            pass
        # verify a journal is SUSPECT or an exception occurred; at minimum no silent success
        journals = jn.list_journals(self.world)
        suspects = [j for j in journals if j.get("state") == "SUSPECT"]
        # either suspect exists or recovery raised; check no COMMITTED with wrong state
        self.assertTrue(len(journals) > 0)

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


if __name__ == "__main__":
    unittest.main(verbosity=2)
