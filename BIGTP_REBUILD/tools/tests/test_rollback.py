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


class Base(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="rbtest_")
        self.world, self.path, self.name = make_world(self.tmp)
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)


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
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger = jn.load_ledger(ledger_path)
        ledger["files"][self.name]["restored"] = False
        jn.save_ledger(ledger_path, ledger)
        with self.assertRaises(jn.InconsistentState):
            rr.restore_world(self.world)

    def test_second_sum_impossible(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        a0, _ = read_tp(self.path)
        rr.restore_world(self.world)
        a1, _ = read_tp(self.path)
        self.assertEqual(a0, a1)
        self.assertEqual(a0, 2996220978)


class TestLegitimateStockChanges(Base):
    def test_restore_after_legitimate_gain(self):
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

    def test_restore_after_legitimate_spend(self):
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

    def test_restore_preserves_other_fields(self):
        rp.prepare_world(self.world)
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

    def test_restore_after_gain_then_second_run_no_duplication(self):
        rp.prepare_world(self.world)
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpint"] = (nbt.TAG_INT, 1800000000)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        a1, _ = read_tp(self.path)
        rr.restore_world(self.world)
        a2, _ = read_tp(self.path)
        self.assertEqual(a1, a2)

    def test_restore_refuses_authority_present_after_tamper(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger = jn.load_ledger(ledger_path)
        ledger["files"][self.name]["restored"] = False
        jn.save_ledger(ledger_path, ledger)
        with self.assertRaises(jn.InconsistentState):
            rr.restore_world(self.world)


class TestNBTTypePreservation(Base):
    def test_types_preserved_roundtrip(self):
        rp.prepare_world(self.world)
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        self.assertNotIn("jrmcTpL", pp)
        self.assertEqual(pp["jrmcTpint"][0], nbt.TAG_INT)


class TestBackupDirect(unittest.TestCase):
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

    def test_hash_mismatch_raises(self):
        shutil.copy2(self.path, self.backup_path)
        recorded = "0" * 64
        with self.assertRaises(jn.InconsistentState):
            rp._ensure_backup(self.path, self.backup_path, recorded)

    def test_old_without_hash_matching(self):
        shutil.copy2(self.path, self.backup_path)
        h = rp._ensure_backup(self.path, self.backup_path, None)
        self.assertEqual(h, jn.sha256_file(self.backup_path))

    def test_old_without_hash_divergent(self):
        shutil.copy2(self.path, self.backup_path)
        with open(self.path, "ab") as f:
            f.write(b"\x00")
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

    def test_dry_run_does_not_modify(self):
        rp.prepare_world(self.world, dry_run=True)
        # no backup dir created
        broot = jn.backup_root(self.world)
        self.assertFalse(os.path.exists(broot))

    def test_restore_dry_run_does_not_modify(self):
        rp.prepare_world(self.world)
        before = sha256(self.path)
        rr.restore_world(self.world, dry_run=True)
        after = sha256(self.path)
        self.assertEqual(before, after)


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
        shutil.copy2(backup_path, self.path)
        with open(backup_path, "ab") as f:
            f.write(b"\x00")
        with self.assertRaises(jn.InconsistentState):
            rp.prepare_world(self.world)

    def test_legitimate_mirror_change_not_suspect(self):
        rp.prepare_world(self.world)
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpint"] = (nbt.TAG_INT, 12345)
        pp["someOtherField"] = (nbt.TAG_INT, 99)
        nbt.atomic_save(self.path, rn, node)
        treated = jn.recover_pending(self.world)
        rn2, node2 = nbt.load(self.path)
        pp2 = nbt.player_persisted(node2)
        a2, m2 = nbt.read_tp(pp2)
        self.assertIsNone(a2)
        self.assertEqual(m2, 12345)
        self.assertEqual(pp2.get("someOtherField"), (nbt.TAG_INT, 99))

    def test_structural_invalid_authority_suspect(self):
        rp.prepare_world(self.world)
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpL"] = (nbt.TAG_LONG, 999)
        nbt.atomic_save(self.path, rn, node)
        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertEqual(ledger["files"][self.name].get("state"), "SUSPECT")

    def test_corrupted_nbt_suspect(self):
        rp.prepare_world(self.world)
        with open(self.path, "wb") as f:
            f.write(b"garbage not gzip")
        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        ledger = jn.load_ledger(os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME))
        self.assertEqual(ledger["files"][self.name].get("state"), "SUSPECT")

    def test_concurrency_lock(self):
        lk = jn.acquire_lock(self.world)
        try:
            lk2 = jn.Lock(jn.lock_path(self.world))
            with self.assertRaises(jn.RollbackError):
                lk2.acquire(timeout=0.5)
        finally:
            lk.release()

    def test_lock_not_removed_by_age_alone(self):
        lk = jn.acquire_lock(self.world)
        try:
            os.utime(jn.lock_path(self.world), (0, 0))
            lk2 = jn.Lock(jn.lock_path(self.world))
            with self.assertRaises(jn.RollbackError):
                lk2.acquire(timeout=0.5)
            self.assertTrue(os.path.isfile(jn.lock_path(self.world)))
        finally:
            lk.release()

    def test_lock_removed_when_owner_dead(self):
        lock_path = jn.lock_path(self.world)
        os.makedirs(jn.backup_root(self.world), exist_ok=True)
        with open(lock_path, "w") as f:
            f.write("999999\ndeadtoken\n")
        os.utime(lock_path, (0, 0))
        lk = jn.Lock(lock_path)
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
        rp.prepare_world(self.world)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger = jn.load_ledger(ledger_path)
        ledger["files"][self.name]["hashes"] = {}
        jn.save_ledger(ledger_path, ledger)
        backup_path = os.path.join(jn.backup_root(self.world), self.name)
        shutil.copy2(backup_path, self.path)
        with open(self.path, "ab") as f:
            f.write(b"\x00")
        with self.assertRaises(jn.InconsistentState):
            rp.prepare_world(self.world)

    def test_verify_world_clean(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        ok, issues = jn.verify_world(self.world)
        self.assertTrue(ok, issues)


class TestMirrorValidation(Base):
    def _prepare_and_tamper(self, mirror_node):
        rp.prepare_world(self.world)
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
        self.assertEqual(jn.sha256_file(self.path), before)

    def test_mirror_tag_long_raises_suspect(self):
        before = self._prepare_and_tamper((nbt.TAG_LONG, 123))
        with self.assertRaises(jn.SuspectState):
            rr.restore_world(self.world)
        self.assertEqual(jn.sha256_file(self.path), before)

    def test_mirror_tag_string_raises_suspect(self):
        before = self._prepare_and_tamper((nbt.TAG_STRING, "x"))
        with self.assertRaises(jn.SuspectState):
            rr.restore_world(self.world)
        self.assertEqual(jn.sha256_file(self.path), before)

    def test_mirror_negative_raises_suspect(self):
        before = self._prepare_and_tamper((nbt.TAG_INT, -5))
        with self.assertRaises(jn.SuspectState):
            rr.restore_world(self.world)
        self.assertEqual(jn.sha256_file(self.path), before)

    def test_mirror_valid_after_gain_restores(self):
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

    def test_invalid_no_partial_tp(self):
        before = self._prepare_and_tamper(None)
        try:
            rr.restore_world(self.world)
        except jn.SuspectState:
            pass
        a, m = read_tp(self.path)
        self.assertIsNone(a)

    def test_valid_restore_no_duplication(self):
        rp.prepare_world(self.world)
        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpint"] = (nbt.TAG_INT, 1800000000)
        nbt.atomic_save(self.path, rn, node)
        rr.restore_world(self.world)
        a1, _ = read_tp(self.path)
        rr.restore_world(self.world)
        a2, _ = read_tp(self.path)
        self.assertEqual(a1, a2)


class TestMultiFile(Base):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="multifile_")
        self.world = os.path.join(self.tmp, "world")
        pdata = os.path.join(self.world, "playerdata")
        os.makedirs(pdata, exist_ok=True)
        for n in ["a.dat", "b.dat"]:
            persisted = {"jrmcTpL": (nbt.TAG_LONG, 2996220978),
                          "jrmcTpint": (nbt.TAG_INT, 2147483647)}
            forge = {"PlayerPersisted": (nbt.TAG_COMPOUND, persisted)}
            root = {"ForgeData": (nbt.TAG_COMPOUND, forge)}
            nbt.atomic_save(os.path.join(pdata, n), "", (nbt.TAG_COMPOUND, root))
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_roundtrip_all_files(self):
        rp.prepare_world(self.world)
        for n in ["a.dat", "b.dat"]:
            p = os.path.join(self.world, "playerdata", n)
            a, m = read_tp(p)
            self.assertIsNone(a)
            self.assertEqual(m, INT_MAX)
        rr.restore_world(self.world)
        for n in ["a.dat", "b.dat"]:
            p = os.path.join(self.world, "playerdata", n)
            a, m = read_tp(p)
            self.assertEqual(a, 2996220978)


class TestRestoreRecovery(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="rbrec_")
        self.world, self.path, self.name = make_world(self.tmp)
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_restore_interrupted_after_ledger_recovers_without_duplication(self):
        rp.prepare_world(self.world)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger_before = jn.load_ledger(ledger_path)
        excess = ledger_before["files"][self.name]["excess"]

        jn.set_fault_stage("after_restore_ledger")
        try:
            rr.restore_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)

        a, m = read_tp(self.path)
        self.assertIsNone(a)
        ledger_mid = jn.load_ledger(ledger_path)
        self.assertEqual(ledger_mid["files"][self.name].get("state"), "PREPARED")

        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        ledger_after = jn.load_ledger(ledger_path)
        self.assertEqual(ledger_after["files"][self.name].get("state"), "PREPARED")

        rr.restore_world(self.world)
        a2, m2 = read_tp(self.path)
        expected = INT_MAX + excess
        if expected > LONG_MAX:
            expected = LONG_MAX
        self.assertEqual(a2, expected)
        ledger_final = jn.load_ledger(ledger_path)
        self.assertTrue(ledger_final["files"][self.name].get("restored"))

    def test_restore_interrupted_after_nbt_recovers_committed(self):
        rp.prepare_world(self.world)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger_before = jn.load_ledger(ledger_path)
        excess = ledger_before["files"][self.name]["excess"]

        jn.set_fault_stage("after_restore_nbt")
        try:
            rr.restore_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)

        a, m = read_tp(self.path)
        expected = INT_MAX + excess
        if expected > LONG_MAX:
            expected = LONG_MAX
        self.assertEqual(a, expected)

        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        ledger_after = jn.load_ledger(ledger_path)
        self.assertEqual(ledger_after["files"][self.name].get("state"), "COMMITTED")
        self.assertTrue(ledger_after["files"][self.name].get("restored"))

        a0, _ = read_tp(self.path)
        rr.restore_world(self.world)
        a1, _ = read_tp(self.path)
        self.assertEqual(a0, a1)

    def test_restore_interrupted_after_nbt_unexpected_value_suspect(self):
        rp.prepare_world(self.world)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)

        jn.set_fault_stage("after_restore_nbt")
        try:
            rr.restore_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)

        rn, node = nbt.load(self.path)
        pp = nbt.player_persisted(node)
        pp["jrmcTpL"] = (nbt.TAG_LONG, 12345)
        nbt.atomic_save(self.path, rn, node)

        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        ledger_after = jn.load_ledger(ledger_path)
        self.assertEqual(ledger_after["files"][self.name].get("state"), "SUSPECT")


class TestPrepareRecovery(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="rbpreprec_")
        self.world, self.path, self.name = make_world(self.tmp)
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_prepare_interrupted_after_ledger_recovers(self):
        jn.set_fault_stage("after_prepare_ledger")
        try:
            rp.prepare_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)

        a, m = read_tp(self.path)
        self.assertEqual(a, 2996220978)

        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger_after = jn.load_ledger(ledger_path)
        self.assertEqual(ledger_after["files"][self.name].get("state"), "COMMITTED")
        self.assertTrue(ledger_after["files"][self.name].get("prepared"))

        a2, m2 = read_tp(self.path)
        self.assertIsNone(a2)
        self.assertEqual(m2, INT_MAX)

    def test_prepare_interrupted_after_nbt_recovers(self):
        jn.set_fault_stage("after_prepare_nbt")
        try:
            rp.prepare_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)

        a, m = read_tp(self.path)
        self.assertIsNone(a)
        self.assertEqual(m, INT_MAX)

        treated = jn.recover_pending(self.world)
        self.assertTrue(len(treated) >= 1)
        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        ledger_after = jn.load_ledger(ledger_path)
        self.assertEqual(ledger_after["files"][self.name].get("state"), "COMMITTED")

class TestDryRunReadOnly(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="rbdry_")
        self.world, self.path, self.name = make_world(self.tmp)
        jn.set_fault_stage(None)

    def tearDown(self):
        jn.set_fault_stage(None)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def _hashes(self):
        broot = jn.backup_root(self.world)
        ledger_path = os.path.join(broot, jn.LEDGER_NAME)
        files = [self.path]
        if os.path.isfile(ledger_path):
            files.append(ledger_path)
        backup_path = os.path.join(broot, self.name)
        if os.path.isfile(backup_path):
            files.append(backup_path)
        lock = jn.lock_path(self.world)
        if os.path.isfile(lock):
            files.append(lock)
        h = {}
        for f in files:
            h[f] = jn.sha256_file(f)
        dirlist = sorted(os.listdir(broot)) if os.path.isdir(broot) else []
        return h, dirlist

    def test_prepare_dry_run_no_changes(self):
        shutil.rmtree(self.tmp, ignore_errors=True)
        self.tmp = tempfile.mkdtemp(prefix="rbdry_")
        self.world, self.path, self.name = make_world(self.tmp)
        h0, d0 = self._hashes()
        rp.prepare_world(self.world, dry_run=True)
        h1, d1 = self._hashes()
        self.assertEqual(h0, h1)
        self.assertEqual(d0, d1)

    def test_restore_dry_run_no_changes(self):
        rp.prepare_world(self.world)
        h0, d0 = self._hashes()
        rr.restore_world(self.world, dry_run=True)
        h1, d1 = self._hashes()
        self.assertEqual(h0, h1)
        self.assertEqual(d0, d1)

    def test_dry_run_with_pending_transaction(self):
        rp.prepare_world(self.world)
        jn.set_fault_stage("after_restore_ledger")
        try:
            rr.restore_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)
        h0, d0 = self._hashes()
        rr.restore_world(self.world, dry_run=True)
        h1, d1 = self._hashes()
        self.assertEqual(h0, h1)
        self.assertEqual(d0, d1)

    def test_dry_run_invalid_playerdata_no_changes(self):
        with open(self.path, "wb") as f:
            f.write(b"garbage")
        h0, d0 = self._hashes()
        try:
            rp.prepare_world(self.world, dry_run=True)
        except Exception:
            pass
        h1, d1 = self._hashes()
        self.assertEqual(h0, h1)
        self.assertEqual(d0, d1)

    def test_dry_run_invalid_ledger_no_changes(self):
        broot = jn.backup_root(self.world)
        os.makedirs(broot, exist_ok=True)
        ledger_path = os.path.join(broot, jn.LEDGER_NAME)
        with open(ledger_path, "w") as f:
            f.write("{not json")
        h0, d0 = self._hashes()
        try:
            rr.restore_world(self.world, dry_run=True)
        except Exception:
            pass
        h1, d1 = self._hashes()
        self.assertEqual(h0, h1)
        self.assertEqual(d0, d1)

class TestSingleCycle(Base):
    """Formalizacao da Alternativa B: ciclo unico por instancia/copia do mundo."""

    def test_first_prepare_dry_run_allowed(self):
        import io
        import contextlib
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rp.prepare_world(self.world, dry_run=True)
        out = buf.getvalue()
        self.assertNotIn("REJEITADO", out)
        self.assertIn("prep", out.lower())

    def test_second_prepare_dry_run_rejected(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        import io
        import contextlib
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rp.prepare_world(self.world, dry_run=True)
        out = buf.getvalue()
        self.assertIn("REJEITADO", out)
        self.assertIn("ciclo", out.lower())

    def test_second_prepare_rejected(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)

        ledger_path = os.path.join(jn.backup_root(self.world), jn.LEDGER_NAME)
        backup_path = os.path.join(jn.backup_root(self.world), self.name)
        broot = jn.backup_root(self.world)
        h_path = jn.sha256_file(self.path)
        h_ledger = jn.sha256_file(ledger_path)
        h_backup = jn.sha256_file(backup_path)
        files_before = sorted(os.listdir(broot))

        with self.assertRaises(jn.InconsistentState) as ctx:
            rp.prepare_world(self.world)
        self.assertIn("ciclo", str(ctx.exception).lower())

        # Nenhuma modificacao: playerdata, ledger, backup e listagem do diretorio.
        self.assertEqual(jn.sha256_file(self.path), h_path)
        self.assertEqual(jn.sha256_file(ledger_path), h_ledger)
        self.assertEqual(jn.sha256_file(backup_path), h_backup)
        self.assertEqual(sorted(os.listdir(broot)), files_before)

    def test_second_prepare_rejected_full_integrity(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        broot = jn.backup_root(self.world)
        ledger_path = os.path.join(broot, jn.LEDGER_NAME)
        backup_path = os.path.join(broot, self.name)
        jdir = jn.journal_dir(self.world)

        def snapshot():
            h = {}
            h[self.path] = jn.sha256_file(self.path)
            h[ledger_path] = jn.sha256_file(ledger_path)
            h[backup_path] = jn.sha256_file(backup_path)
            lock = jn.lock_path(self.world)
            if os.path.isfile(lock):
                h[lock] = jn.sha256_file(lock)
            if os.path.isdir(jdir):
                for fn in sorted(os.listdir(jdir)):
                    fp = os.path.join(jdir, fn)
                    if os.path.isfile(fp):
                        h[fp] = jn.sha256_file(fp)
            allfiles = []
            for root, dirs, files in os.walk(broot):
                for f in files:
                    allfiles.append(os.path.relpath(os.path.join(root, f), broot))
            return h, sorted(allfiles)

        h0, files0 = snapshot()
        with self.assertRaises(jn.InconsistentState):
            rp.prepare_world(self.world)
        h1, files1 = snapshot()
        self.assertEqual(h0, h1)
        self.assertEqual(files0, files1)

    def test_prepare_after_recovery_of_interrupted_prepare(self):
        jn.set_fault_stage("after_prepare_ledger")
        try:
            rp.prepare_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)
        jn.recover_pending(self.world)
        # ciclo nao concluido -> prepare permitido (idempotente)
        rp.prepare_world(self.world)
        a, m = read_tp(self.path)
        self.assertIsNone(a)
        self.assertEqual(m, INT_MAX)

    def test_prepare_after_recovery_of_interrupted_restore_rejected(self):
        rp.prepare_world(self.world)
        jn.set_fault_stage("after_restore_nbt")
        try:
            rr.restore_world(self.world)
        except jn.FaultInjected:
            pass
        jn.set_fault_stage(None)
        jn.recover_pending(self.world)
        # ciclo concluido -> nova prepare rejeitada
        with self.assertRaises(jn.InconsistentState) as ctx:
            rp.prepare_world(self.world)
        self.assertIn("ciclo", str(ctx.exception).lower())

    def test_second_prepare_rejected_dry_run_no_raise(self):
        rp.prepare_world(self.world)
        rr.restore_world(self.world)
        # dry-run nao deve levantar; apenas informa e retorna.
        rp.prepare_world(self.world, dry_run=True)

    def test_concurrency_precheck_vs_lock_revalidation(self):
        """Corrida deterministica entre pre-check (somente leitura) e aquisicao
        do lock: processo B executa restore real; a revalidacao sob lock rejeita
        a operacao A sem escrever nada."""
        import unittest.mock

        # 1. Prepare the world (ciclo NAO concluido: COMMITTED mas nao restored)
        rp.prepare_world(self.world)

        broot = jn.backup_root(self.world)
        ledger_path = os.path.join(broot, jn.LEDGER_NAME)
        backup_path = os.path.join(broot, self.name)
        jdir = jn.journal_dir(self.world)

        # Helper: snapshot of all relevant state
        def snapshot():
            s = {}
            s["playerdata"] = jn.sha256_file(self.path)
            s["ledger"] = jn.sha256_file(ledger_path)
            s["backup"] = jn.sha256_file(backup_path)
            s["files"] = sorted(os.listdir(broot))
            if os.path.isdir(jdir):
                s["journals"] = sorted(os.listdir(jdir))
            else:
                s["journals"] = []
            return s

        # Save reference to original acquire_lock BEFORE patching
        _real_acquire = jn.acquire_lock

        # Track pre-check occurrence
        pre_check_calls = {"count": 0}
        real_cycle_completed = rp._cycle_completed

        def tracked_cycle_completed(ledger_arg):
            pre_check_calls["count"] += 1
            if pre_check_calls["count"] == 1:
                # Pre-check: ciclo ainda nao concluido
                return False
            # Re-validation (e posteriores): funcao real
            return real_cycle_completed(ledger_arg)

        # Snapshot after B completes (captured inside interceptor)
        snapshot_after_b = {"value": None}

        acquire_call_count = {"n": 0}

        def intercepted_acquire(world_arg, timeout=30.0):
            acquire_call_count["n"] += 1
            if acquire_call_count["n"] == 1:
                # Process A's lock request: run B's REAL restore first
                rr.restore_world(world_arg)
                # Capture snapshot after B completes, before A acquires lock
                snapshot_after_b["value"] = snapshot()
                # Now acquire lock for A
                return _real_acquire(world_arg, timeout)
            else:
                # B's internal lock request (or any subsequent): delegate
                return _real_acquire(world_arg, timeout)

        with unittest.mock.patch.object(rp, "_cycle_completed", tracked_cycle_completed), \
             unittest.mock.patch.object(jn, "acquire_lock", intercepted_acquire):
            with self.assertRaises(jn.InconsistentState) as ctx:
                rp.prepare_world(self.world)

        # Capture snapshot after A's rejection
        snapshot_after_a = snapshot()

        msg = str(ctx.exception)
        self.assertIn("REJEITADO", msg)
        self.assertIn("ciclo", msg.lower())

        # Pre-check realmente ocorreu antes da conclusao de B
        self.assertGreaterEqual(pre_check_calls["count"], 2,
                                "pre-check e revalidacao devem ambas executar")

        # B concluiu o ciclo (revalidacao de A acontece depois de B)
        post_ledger = jn.load_ledger(ledger_path)
        self.assertTrue(real_cycle_completed(post_ledger),
                        "ledger deve mostrar ciclo concluido apos restore real de B")

        # NBT contem autoridade LONG restaurada por B
        a, m = read_tp(self.path)
        self.assertIsNotNone(a, "autoridade LONG deve estar presente apos restore")
        self.assertEqual(a, 2996220978,
                         "autoridade LONG deve ser o saldo original restaurado")

        # Ledger possui estado real produzido por restore_world()
        entry = post_ledger["files"][self.name]
        self.assertTrue(entry.get("restored"), "restored deve ser True")
        self.assertEqual(entry.get("state"), "COMMITTED")
        self.assertIsNotNone(entry.get("txid_restore"), "txid_restore deve existir")
        self.assertIsNotNone(entry.get("restored_at"), "restored_at deve existir")

        # Snapshot after B == snapshot after A (A nao alterou nada)
        self.assertEqual(snapshot_after_b["value"]["playerdata"],
                         snapshot_after_a["playerdata"],
                         "playerdata nao deve ser alterado por A")
        self.assertEqual(snapshot_after_b["value"]["ledger"],
                         snapshot_after_a["ledger"],
                         "ledger nao deve ser alterado por A")
        self.assertEqual(snapshot_after_b["value"]["backup"],
                         snapshot_after_a["backup"],
                         "backup nao deve ser alterado por A")
        self.assertEqual(snapshot_after_b["value"]["files"],
                         snapshot_after_a["files"],
                         "listagem de arquivos nao deve mudar")
        self.assertEqual(snapshot_after_b["value"]["journals"],
                         snapshot_after_a["journals"],
                         "journals nao devem mudar")

        # Lock liberado corretamente
        self.assertFalse(os.path.isfile(jn.lock_path(self.world)))


if __name__ == "__main__":
    unittest.main(verbosity=2)
