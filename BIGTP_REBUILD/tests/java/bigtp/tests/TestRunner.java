package bigtp.tests;

import java.util.ArrayList;
import java.util.List;

/** Entry point for the offline test suite. Exits non-zero when any test fails. */
public final class TestRunner {

    private final List<String> passed = new ArrayList<String>();
    private final List<String> failed = new ArrayList<String>();

    public static void main(String[] args) {
        TestRunner runner = new TestRunner();
        runner.run("store: empty tag reads zero", TpStoreTests::emptyReadsZero);
        runner.run("store: integer boundary values", TpStoreTests::boundaryValues);
        runner.run("store: migration from legacy int", TpStoreTests::migrateFromInt);
        runner.run("store: migration from ancient short", TpStoreTests::migrateFromShort);
        runner.run("store: migration is idempotent", TpStoreTests::migrationIdempotent);
        runner.run("store: negative stored value normalises", TpStoreTests::negativeNormalises);
        runner.run("store: gain saturates at Long.MAX", TpStoreTests::gainSaturates);
        runner.run("store: gain caps per event at getMaxTP", TpStoreTests::gainCapsPerEvent);
        runner.run("store: spend floors at zero", TpStoreTests::spendFloorsAtZero);
        runner.run("store: mirror saturates at Integer.MAX", TpStoreTests::mirrorSaturates);
        runner.run("store: legacy int write above INT_MAX", TpStoreTests::legacyWriteAboveIntMax);
        runner.run("store: legacy int write below INT_MAX", TpStoreTests::legacyWriteBelowIntMax);
        runner.run("store: legacy write above INT_MAX cannot multiply", TpStoreTests::legacyWriteDoesNotMultiply);
        runner.run("store: wrapped gain is rejected", TpStoreTests::wrappedGainRejected);
        runner.run("store: two tags stay isolated", TpStoreTests::isolation);
        runner.run("store: unrelated keys preserved", TpStoreTests::unrelatedKeysPreserved);
        runner.run("migrate: jrmcTplong at 2^31", TpMigrationTests::legacyLongAtIntBoundary);
        runner.run("migrate: jrmcTplong at 2^32", TpMigrationTests::legacyLongAbove32Bits);
        runner.run("migrate: jrmcTplong at 9e18", TpMigrationTests::legacyLongNineQuintillion);
        runner.run("migrate: jrmcTplong at Long.MAX", TpMigrationTests::legacyLongMax);
        runner.run("migrate: jrmcTplong zero", TpMigrationTests::legacyLongZero);
        runner.run("migrate: jrmcTplong negative", TpMigrationTests::legacyLongNegative);
        runner.run("migrate: only jrmcTpint", TpMigrationTests::onlyMirror);
        runner.run("migrate: only jrmcTp short", TpMigrationTests::onlyAncientShort);
        runner.run("migrate: current authority wins over legacy long",
                TpMigrationTests::authorityWinsOverLegacyLong);
        runner.run("migrate: repeated migration is idempotent",
                TpMigrationTests::migrationIsIdempotent);
        runner.run("migrate: write and read after migration",
                TpMigrationTests::writeAndReadAfterMigration);
        runner.run("migrate: legacy long stays in sync for rollback",
                TpMigrationTests::legacyLongStaysInSyncForRollback);
        runner.run("migrate: wrong-typed jrmcTplong is rejected",
                TpMigrationTests::wrongTypeLegacyLongIsRejected);
        runner.run("migrate: wrong-typed jrmcTpL is rejected",
                TpMigrationTests::wrongTypeAuthorityIsRejected);
        runner.run("migrate: no diagnostic on a healthy save",
                TpMigrationTests::diagnosticsSilentOnHealthyMigration);
        runner.run("access: setCompat forwards other keys", TpAccessTests::setCompatForwards);
        runner.run("access: setCompat applies TP delta", TpAccessTests::setCompatAppliesDelta);
        runner.run("access: read above INT_MAX saturates", TpAccessTests::readIntSaturates);
        runner.run("access: forget releases the tracked state",
                TpAccessTests::forgetReleasesTrackedState);
        runner.run("access: stale bookkeeping expires", TpAccessTests::staleStateExpires);
        runner.run("log: enabled by default", BigTpLogTests::enabledByDefault);
        runner.run("log: writes timestamped lines", BigTpLogTests::writesTimestampedLines);
        runner.run("log: rotates at the size limit", BigTpLogTests::rotatesAtTheLimit);
        runner.run("log: collapses repeated lines", BigTpLogTests::collapsesRepeatedLines);
        runner.run("log: an unwritable path never throws",
                BigTpLogTests::survivesAnUnwritablePath);
        runner.run("patch: both confirmation messages read the long balance",
                bigtp.patcher.MessageRewriteTest::rewritesBothMessages);
        runner.run("patch: the delta stays on the int overload",
                bigtp.patcher.MessageRewriteTest::leavesTheDeltaAsInt);
        runner.run("patch: rewrite stops where the total slot is reused",
                bigtp.patcher.MessageRewriteTest::stopsWhereTheTotalSlotIsReused);
        runner.run("patch: site count is reported",
                bigtp.patcher.MessageRewriteTest::reportsTheSiteCount);
        runner.run("patch: the 'gone wasted' claim is neutralised",
                bigtp.patcher.MessageRewriteTest::neutralisesTheWastedClaim);
        runner.run("guard: the real shape is accepted",
                bigtp.patcher.DeltaGuardTest::acceptsCorrectShape);
        runner.run("guard: a delta that is not parsed is rejected",
                bigtp.patcher.DeltaGuardTest::rejectsDeltaNotFromParse);
        runner.run("guard: a reused total slot is rejected",
                bigtp.patcher.DeltaGuardTest::rejectsSlotReuseBeforeWrite);
        runner.run("guard: a base not read from the tag is rejected",
                bigtp.patcher.DeltaGuardTest::rejectsBaseNotFromTag);
        runner.run("guard: delta + delta is rejected",
                bigtp.patcher.DeltaGuardTest::rejectsDeltaAddedToItself);
        runner.run("guard: a delta parsed after the sum is rejected",
                bigtp.patcher.DeltaGuardTest::rejectsDeltaStoredAfterTotal);

        System.out.println();
        System.out.println("PASSED: " + runner.passed.size());
        for (String name : runner.passed) {
            System.out.println("  PASS " + name);
        }
        System.out.println("FAILED: " + runner.failed.size());
        for (String name : runner.failed) {
            System.out.println("  FAIL " + name);
        }
        if (!runner.failed.isEmpty()) {
            System.exit(1);
        }
    }

    private interface Case {
        void run() throws Exception;
    }

    private void run(String name, Case test) {
        try {
            test.run();
            passed.add(name);
        } catch (Throwable t) {
            failed.add(name + " -> " + t);
        }
    }
}
