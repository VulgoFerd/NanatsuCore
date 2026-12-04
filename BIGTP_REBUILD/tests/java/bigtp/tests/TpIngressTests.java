package bigtp.tests;

import bigtp.core.TpAccess;
import bigtp.core.TpIngress;
import bigtp.core.TpStore;
import net.minecraft.nbt.NBTTagCompound;

/** Client-supplied TP amounts: refused, clamped, and never able to inflate the balance. */
final class TpIngressTests {

    private TpIngressTests() {
    }

    private static NBTTagCompound withBalance(long value) {
        NBTTagCompound nbt = new NBTTagCompound();
        TpAccess.set(nbt, value);
        return nbt;
    }

    static void refusesNonPositive() {
        Assert.equal("zero", TpIngress.Verdict.NOT_POSITIVE, TpIngress.check(0L));
        Assert.equal("negative", TpIngress.Verdict.NOT_POSITIVE, TpIngress.check(-1L));
        Assert.equal("int min", TpIngress.Verdict.NOT_POSITIVE,
                TpIngress.check(Integer.MIN_VALUE));
        Assert.equal("long min", TpIngress.Verdict.NOT_POSITIVE,
                TpIngress.check(Long.MIN_VALUE));
        Assert.equal("zero sanitises to zero", 0L, TpIngress.sanitized(-500L));
    }

    static void capsAboveTheOriginalCeiling() {
        Assert.equal("one above 2e9", TpIngress.Verdict.CAPPED,
                TpIngress.check(TpStore.MAX_GAIN_PER_EVENT + 1L));
        Assert.equal("int max", TpIngress.Verdict.CAPPED,
                TpIngress.check(Integer.MAX_VALUE));
        Assert.equal("sanitised to the cap", TpStore.MAX_GAIN_PER_EVENT,
                TpIngress.sanitized(Integer.MAX_VALUE));
        Assert.equal("long max sanitises to the cap", TpStore.MAX_GAIN_PER_EVENT,
                TpIngress.sanitized(Long.MAX_VALUE));
    }

    static void acceptsLegitimateAmounts() {
        Assert.equal("one", TpIngress.Verdict.ACCEPT, TpIngress.check(1L));
        Assert.equal("small", TpIngress.Verdict.ACCEPT, TpIngress.check(1_000L));
        Assert.equal("exact cap", TpIngress.Verdict.ACCEPT,
                TpIngress.check(TpStore.MAX_GAIN_PER_EVENT));
        Assert.equal("kept as sent", 1_000L, TpIngress.sanitized(1_000L));
    }

    static void countersRecordRejectionsAndCaps() {
        TpIngress.resetCounters();
        TpIngress.sanitized(-1L);
        TpIngress.sanitized(0L);
        TpIngress.sanitized(Integer.MAX_VALUE);
        Assert.equal("rejected counted", 2L, TpIngress.rejected());
        Assert.equal("capped counted", 1L, TpIngress.capped());
        TpIngress.resetCounters();
    }

    /** The patched handler passes the parsed packet amount through {@code gainCompat}. */
    static void invalidAmountCannotIncreaseTheBalance() {
        NBTTagCompound nbt = withBalance(500_000_000L);
        TpAccess.gainCompat(nbt, TpStore.KEY_MIRROR, -100);
        Assert.equal("negative ignored", 500_000_000L, TpAccess.read(nbt));
        TpAccess.gainCompat(nbt, TpStore.KEY_MIRROR, 0);
        Assert.equal("zero ignored", 500_000_000L, TpAccess.read(nbt));
        TpAccess.gainCompat(nbt, TpStore.KEY_MIRROR, Integer.MIN_VALUE);
        Assert.equal("int min ignored", 500_000_000L, TpAccess.read(nbt));
        TpAccess.gainCompat(nbt, TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        Assert.equal("int max clamped to 2e9", 500_000_000L + TpStore.MAX_GAIN_PER_EVENT,
                TpAccess.read(nbt));
        Assert.isTrue("authority, not the int mirror",
                TpAccess.read(nbt) > Integer.MAX_VALUE);
    }

    /** Repeated valid packets are applied one per event; the per-event cap is not a rate limit. */
    static void repeatedPacketsAccumulateOneCapEach() {
        NBTTagCompound nbt = withBalance(0L);
        TpAccess.gainCompat(nbt, TpStore.KEY_MIRROR, 1_000);
        TpAccess.gainCompat(nbt, TpStore.KEY_MIRROR, 1_000);
        Assert.equal("two events", 2_000L, TpAccess.read(nbt));
    }

    /**
     * A replayed request buys one event, never a multiple of it: the per-event ceiling applies to
     * each call and the balance is accumulated, not multiplied.
     */
    static void aReplayCannotExceedOneEventPerCall() {
        NBTTagCompound nbt = withBalance(0L);
        for (int i = 0; i < 3; i++) {
            TpAccess.gainCompat(nbt, TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        }
        Assert.equal("three calls, three capped events", 3L * TpStore.MAX_GAIN_PER_EVENT,
                TpAccess.read(nbt));
    }

    /**
     * Out-of-order write: a legacy absolute write uses the current balance as the reference, so a
     * stale saturated value is a no-op instead of a second gain.
     */
    static void aStaleSaturatedLegacyWriteCannotRaiseTheBalance() {
        NBTTagCompound nbt = withBalance(3_000_000_000L);
        Assert.equal("mirror is saturated", Integer.MAX_VALUE, TpAccess.readInt(nbt));
        TpAccess.setCompat(nbt, TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        Assert.equal("stale write changed nothing", 3_000_000_000L, TpAccess.read(nbt));
    }

    /** An accepted gain is written to the diagnostic log so a replay is visible. */
    static void acceptedGainsAreLogged() throws Exception {
        java.io.File f = new java.io.File(System.getProperty("java.io.tmpdir"),
                "bigtp-ingress-" + System.nanoTime() + ".log");
        f.delete();
        bigtp.core.BigTpLog.configure(f, 1L << 20);
        bigtp.core.BigTpLog.reset();
        NBTTagCompound nbt = withBalance(10L);
        TpAccess.gainCompat(nbt, TpStore.KEY_MIRROR, 90);
        String text = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
        Assert.isTrue("accepted gain logged", text.contains("INGRESS ACCEPT delta=90"));
        f.delete();
    }

    static void otherKeysAreForwardedUntouched() {
        NBTTagCompound nbt = withBalance(100L);
        TpAccess.gainCompat(nbt, "jrmcExp", -5);
        Assert.equal("forwarded value", -5, nbt.func_74762_e("jrmcExp"));
        Assert.equal("balance untouched", 100L, TpAccess.read(nbt));
    }
}
