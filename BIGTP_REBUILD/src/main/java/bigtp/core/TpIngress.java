package bigtp.core;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Validation of TP amounts that arrive from the client.
 *
 * <p>The only TP value JRMCore takes from a client is the amount collected by
 * {@code JRMCorePacHanS.handleData} (minigame/reward collection). The stock code parses it with
 * {@code Integer.parseInt}, adds it to the current balance and writes the result. This class is
 * the single place where such an amount is checked before the balance changes.
 *
 * <p>Rules, all consistent with the original mechanics:
 * <ul>
 *   <li>a non-positive amount is refused — the original path is a reward, so a negative value can
 *       only come from a modified client;</li>
 *   <li>a value above {@link TpStore#MAX_GAIN_PER_EVENT} (2.000.000.000, the original
 *       {@code getMaxTP()} ceiling) is clamped to it instead of rejected, so the packet still
 *       behaves like the original one-event cap.</li>
 * </ul>
 *
 * <p>Everything else is <em>not</em> solved here on purpose: the reward value itself is born on the
 * server, from {@code JRMCoreConfig.ssc} (see {@code REMAINING_RISKS.md} R2 — the client only sends
 * the purchase code and packet type 80; the value comes from {@code parseInt(sscEntry.substring(2))}
 * server-side). What a modified client can still do is repeat a valid request; the per-event cap
 * (2e9) and the use counter / remote response remain the defences, and {@code TpIngress} makes any
 * repetition visible in {@code bigtp-debug.log}. See {@code COMPATIBILITY_MATRIX.md} /
 * {@code REMAINING_RISKS.md}.
 */
public final class TpIngress {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    /** Optional administrative ceiling: {@code -Dbigtp.maxgain=<n>}; 0 or absent = default. */
    private static final long CONFIGURED_CAP = readConfiguredCap();

    private static final AtomicLong REJECTED = new AtomicLong();
    private static final AtomicLong CAPPED = new AtomicLong();

    /** Result of validating one client-supplied amount. */
    public enum Verdict {
        /** Amount accepted as sent. */
        ACCEPT,
        /** Amount accepted but reduced to the per-event ceiling. */
        CAPPED,
        /** Zero or negative amount refused. */
        NOT_POSITIVE
    }

    private TpIngress() {
    }

    /** Classifies one client-supplied amount. */
    public static Verdict check(long amount) {
        if (amount <= 0L) {
            return Verdict.NOT_POSITIVE;
        }
        if (amount > cap()) {
            return Verdict.CAPPED;
        }
        return Verdict.ACCEPT;
    }

    /**
     * The amount that may actually be applied: {@code 0} for a refused value, the cap for a value
     * above it, and the amount itself otherwise.
     */
    public static long sanitized(long amount) {
        Verdict verdict = check(amount);
        if (verdict == Verdict.NOT_POSITIVE) {
            REJECTED.incrementAndGet();
            return 0L;
        }
        if (verdict == Verdict.CAPPED) {
            CAPPED.incrementAndGet();
            return cap();
        }
        return amount;
    }

    /** Effective per-event ceiling. */
    public static long cap() {
        if (CONFIGURED_CAP > 0L) {
            return Math.min(CONFIGURED_CAP, TpStore.MAX_GAIN_PER_EVENT);
        }
        return TpStore.MAX_GAIN_PER_EVENT;
    }

    /** Number of refused amounts since JVM start (diagnostics and tests). */
    public static long rejected() {
        return REJECTED.get();
    }

    /** Number of amounts reduced to the ceiling since JVM start. */
    public static long capped() {
        return CAPPED.get();
    }

    /** Clears the counters; tests only. */
    public static void resetCounters() {
        REJECTED.set(0L);
        CAPPED.set(0L);
    }

    private static long readConfiguredCap() {
        try {
            String raw = System.getProperty("bigtp.maxgain");
            if (raw == null || raw.trim().isEmpty()) {
                return 0L;
            }
            return Long.parseLong(raw.trim());
        } catch (RuntimeException ignored) {
            // A malformed flag must never break gameplay; the default cap stays in effect.
            return 0L;
        }
    }
}
