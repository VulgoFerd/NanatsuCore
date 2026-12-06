package bigtp.tests;

import java.util.ArrayList;
import java.util.List;

/** Entry point for the offline test suite. Exits non-zero when any test fails. */
public final class TestRunner {

    private final List<String> passed = new ArrayList<String>();
    private final List<String> failed = new ArrayList<String>();

    public static void main(String[] args) {
        TestRunner runner = new TestRunner();
        runner.run("log: suite output goes to a temp file",
                ProtocolTests::suiteRedirectsTheLog);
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
        runner.run("store: mirror write cannot override the authority",
                TpStoreTests::mirrorWriteCannotOverrideAuthority);
        runner.run("store: Long.MAX_VALUE round trip", TpStoreTests::longMaxRoundTrip);
        runner.run("store: a negative balance cannot be produced",
                TpStoreTests::negativeCannotBeProduced);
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
        runner.run("access: spendTracked refuses over-spend", TpAccessTests::spendTrackedRefusesOverSpend);
        runner.run("access: forget releases the tracked state",
                TpAccessTests::forgetReleasesTrackedState);
                runner.run("access: stale bookkeeping expires",
                TpAccessTests::staleStateExpires);
        runner.run("access: 5000 lifecycles do not leak",
                TpAccessTests::manyLifecyclesDoNotLeak);
        runner.run("access: 2000 stale entries expire in one sweep",
                TpAccessTests::expiryAtScale);
        runner.run("log: enabled by default", BigTpLogTests::enabledByDefault);
        runner.run("log: writes timestamped lines", BigTpLogTests::writesTimestampedLines);
        runner.run("log: rotates at the size limit", BigTpLogTests::rotatesAtTheLimit);
        runner.run("log: creates a missing directory", BigTpLogTests::createsMissingDirectories);
        runner.run("round: non-finite inputs do not throw (stat-sheet crash fix)",
                RoundCrashFixTest::nonFiniteValuesDoNotThrow);
        runner.run("round: finite doubles match the stock BigDecimal(String) result",
                RoundCrashFixTest::finiteValuesMatchTheStockImplementation);
        runner.run("round: finite floats match the stock BigDecimal(String) result",
                RoundCrashFixTest::finiteFloatsMatchTheStockImplementation);
        runner.run("cost: matches the original formula inside the int range",
                AttributeCostTests::matchesTheOriginalFormulaInsideTheIntRange);
        runner.run("cost: x1000 above the int ceiling returns the exact sum",
                AttributeCostTests::returnsTheExactCostAboveTheIntCeiling);
        runner.run("cost: large totals stay positive and exact",
                AttributeCostTests::largeTotalsStayPositiveAndExact);
        runner.run("cost: original guards are preserved",
                AttributeCostTests::preservesTheOriginalGuards);
        runner.run("parity: GUI cost equals the handleUpgrade deduction, all modes",
                GuiChargeParityTest::displayedCostEqualsTheDeduction);
        runner.run("parity: x1000 above 2.147.483.647 is shown and charged exactly",
                GuiChargeParityTest::x1000AboveIntMaxIsChargedExactly);
        runner.run("parity: unknown mode keeps GUI and charge equal",
                GuiChargeParityTest::unknownModeKeepsParity);
        runner.run("log: collapses repeated lines", BigTpLogTests::collapsesRepeatedLines);
        runner.run("log: an unwritable path never throws",
                BigTpLogTests::survivesAnUnwritablePath);
        runner.run("protocol: the current header is accepted",
                ProtocolTests::acceptsCurrentVersion);
        runner.run("protocol: a truncated frame is refused",
                ProtocolTests::refusesTruncatedFrame);
        runner.run("protocol: a frame ending inside the payload is refused",
                ProtocolTests::refusesAFrameThatEndsInsideThePayload);
        runner.run("protocol: a stock (headerless) packet is refused",
                ProtocolTests::refusesStockPacket);
        runner.run("protocol: an older layout is refused",
                ProtocolTests::refusesOlderVersion);
        runner.run("protocol: a newer layout is refused",
                ProtocolTests::refusesNewerVersion);
        runner.run("protocol: a garbage version is refused",
                ProtocolTests::refusesGarbageVersion);
        runner.run("protocol: the layout is described for the log",
                ProtocolTests::describesTheLayout);
        runner.run("protocol: rejections are logged", ProtocolTests::rejectionsAreLogged);
        runner.run("ingress: non-positive amounts are refused",
                TpIngressTests::refusesNonPositive);
        runner.run("ingress: above the original ceiling is clamped",
                TpIngressTests::capsAboveTheOriginalCeiling);
        runner.run("ingress: legitimate amounts pass", TpIngressTests::acceptsLegitimateAmounts);
        runner.run("ingress: rejections and clamps are counted",
                TpIngressTests::countersRecordRejectionsAndCaps);
        runner.run("ingress: an invalid amount cannot raise the balance",
                TpIngressTests::invalidAmountCannotIncreaseTheBalance);
        runner.run("ingress: repeated packets add one event each",
                TpIngressTests::repeatedPacketsAccumulateOneCapEach);
        runner.run("ingress: other keys are forwarded untouched",
                TpIngressTests::otherKeysAreForwardedUntouched);
        runner.run("ingress: a replay cannot exceed one event per call",
                TpIngressTests::aReplayCannotExceedOneEventPerCall);
        runner.run("ingress: a stale saturated legacy write is a no-op",
                TpIngressTests::aStaleSaturatedLegacyWriteCannotRaiseTheBalance);
        runner.run("ingress: accepted gains are logged",
                TpIngressTests::acceptedGainsAreLogged);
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
        runner.run("command: guard inserted in the real ComJrmctp bytecode",
                bigtp.patcher.CommandGuardTest::insertsGuardInTheRealBytecode);
        runner.run("command: missing take write refuses the patch",
                bigtp.patcher.CommandGuardTest::refusesWhenTheTakeWriteIsMissing);
        runner.run("command: missing RETURN refuses the patch",
                bigtp.patcher.CommandGuardTest::refusesWhenThereIsNoReturn);
        runner.run("command: amount local not from Long.parseLong refuses the patch",
                bigtp.patcher.CommandGuardTest::refusesWhenLocalSixIsNotTheParsedAmount);
        runner.run("command: tracked spend refuses without touching authority or mirror",
                bigtp.patcher.CommandGuardTest::trackedSpendMatchesTheGuardSemantics);
        runner.run("command: insufficient-balance message is clear and sent",
                bigtp.patcher.CommandGuardTest::refusalMessageIsClearAndSent);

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
