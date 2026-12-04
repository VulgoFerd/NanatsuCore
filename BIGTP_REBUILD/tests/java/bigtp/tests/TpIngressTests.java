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

    static void otherKeysAreForwardedUntouched() {
        NBTTagCompound nbt = withBalance(100L);
        TpAccess.gainCompat(nbt, "jrmcExp", -5);
        Assert.equal("forwarded value", -5, nbt.func_74762_e("jrmcExp"));
        Assert.equal("balance untouched", 100L, TpAccess.read(nbt));
    }
}
