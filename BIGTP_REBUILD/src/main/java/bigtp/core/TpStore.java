package bigtp.core;

/**
 * Authoritative TP storage rules.
 *
 * <p>Design summary:
 * <ul>
 *   <li>{@link #KEY_AUTHORITY} (NBT TAG_Long) holds the authoritative balance.</li>
 *   <li>{@link #KEY_MIRROR} (NBT TAG_Int) is the legacy field every original JRMCore code
 *       path reads. It is kept saturated at {@link Integer#MAX_VALUE} and never carries
 *       authority.</li>
 *   <li>{@link #KEY_ANCIENT} (NBT TAG_Short) is the pre-1.3 field migrated by JRMCore itself;
 *       it is honoured only when neither of the newer keys exist.</li>
 * </ul>
 *
 * <p>The balance is always in {@code [0, Long.MAX_VALUE]}. Negative balances are clamped to
 * zero because the original game treats TP as an unsigned quantity (a spend that cannot be
 * paid is refused, never applied as a negative balance).
 */
public final class TpStore {

    /** Authoritative 64-bit balance. */
    public static final String KEY_AUTHORITY = "jrmcTpL";
    /** Legacy 32-bit mirror read by unmodified JRMCore code. */
    public static final String KEY_MIRROR = "jrmcTpint";
    /** Pre-1.3 short field, migrated by JRMCoreComTickH.updatePlayersData. */
    public static final String KEY_ANCIENT = "jrmcTp";

    public static final long MAX = Long.MAX_VALUE;
    public static final long MIN = 0L;

    /**
     * Per-event gain cap, mirroring {@code JRMCoreH.getMaxTP()} (2.000.000.000).
     *
     * <p>The accumulated balance is still free to grow above this value across multiple
     * events; only a single {@link #gain} call is limited, so a large reward cannot be
     * injected in one shot while regular play keeps accumulating.
     */
    public static final long MAX_GAIN_PER_EVENT = 2_000_000_000L;

    private TpStore() {
    }

    /** Clamps an arbitrary long into the representable balance range. */
    public static long clamp(long value) {
        if (value < MIN) {
            return MIN;
        }
        if (value > MAX) {
            return MAX;
        }
        return value;
    }

    /** Saturating addition that never wraps around. */
    public static long addSaturated(long a, long b) {
        if (b > 0 && a > MAX - b) {
            return MAX;
        }
        if (b < 0 && a < MIN - b) {
            return MIN;
        }
        return clamp(a + b);
    }

    /**
     * Reads the authoritative balance, migrating older representations on first use.
     *
     * <p>Migration is idempotent: once {@link #KEY_AUTHORITY} exists it is the only source.
     */
    public static long read(Tag tag) {
        if (tag.has(KEY_AUTHORITY)) {
            long value = tag.getLong(KEY_AUTHORITY);
            if (value < MIN) {
                tag.setLong(KEY_AUTHORITY, MIN);
                tag.setInt(KEY_MIRROR, mirror(MIN));
                return MIN;
            }
            return value;
        }
        long migrated = 0L;
        if (tag.has(KEY_MIRROR)) {
            migrated = tag.getInt(KEY_MIRROR);
        } else if (tag.has(KEY_ANCIENT)) {
            migrated = tag.getShort(KEY_ANCIENT);
        }
        if (migrated < MIN) {
            migrated = MIN;
        }
        tag.setLong(KEY_AUTHORITY, migrated);
        tag.setInt(KEY_MIRROR, mirror(migrated));
        return migrated;
    }

    /** Writes an absolute balance, keeping the legacy mirror consistent. */
    public static long write(Tag tag, long value) {
        long clamped = clamp(value);
        tag.setLong(KEY_AUTHORITY, clamped);
        tag.setInt(KEY_MIRROR, mirror(clamped));
        return clamped;
    }

    /**
     * Adds a gain, capping the per-event delta at {@link #MAX_GAIN_PER_EVENT}.
     * Negative deltas are rejected (use {@link #spend}).
     *
     * <p>The cap applies to a single event only: the accumulated balance keeps growing
     * freely above {@link #MAX_GAIN_PER_EVENT} across successive calls.
     */
    public static long gain(Tag tag, long delta) {
        long current = read(tag);
        if (delta <= 0) {
            return rewriteMirror(tag, current);
        }
        return write(tag, addSaturated(current, Math.min(delta, MAX_GAIN_PER_EVENT)));
    }

    /**
     * Adds a gain without the per-event cap (admin/override path). Negative deltas are
     * rejected (use {@link #spend}).
     */
    public static long gainUncapped(Tag tag, long delta) {
        long current = read(tag);
        if (delta <= 0) {
            return rewriteMirror(tag, current);
        }
        return write(tag, addSaturated(current, delta));
    }

    /** Removes a cost, flooring at zero. Negative costs are rejected. */
    public static long spend(Tag tag, long delta) {
        long current = read(tag);
        if (delta <= 0) {
            return rewriteMirror(tag, current);
        }
        if (delta >= current) {
            return write(tag, MIN);
        }
        return write(tag, current - delta);
    }

    /**
     * Interprets a legacy absolute int write as a delta against the mirror.
     *
     * <p>This is what allows the ~30 unmodified JRMCore statements of the shape
     * {@code newInt = readInt() - cost; writeInt(newInt)} to keep working without rewriting
     * their arithmetic: the delta is exactly {@code newInt - mirror}, and it cancels the
     * saturation of the mirror.
     *
     * @return the resulting authoritative balance
     */
    public static long applyLegacyIntWrite(Tag tag, int newValue) {
        long current = read(tag);
        int mirrorNow = mirror(current);
        long delta = (long) newValue - (long) mirrorNow;
        if (mirrorNow == Integer.MAX_VALUE && newValue < 0) {
            // A gain path added to a saturated mirror and wrapped around. Applying the
            // wrapped delta would corrupt the balance, so the write is ignored and the
            // mirror is re-saturated.
            return rewriteMirror(tag, current);
        }
        return write(tag, addSaturated(current, delta));
    }

    /** Saturates a balance into the legacy 32-bit field domain. */
    public static int mirror(long value) {
        if (value > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        if (value < 0) {
            return 0;
        }
        return (int) value;
    }

    private static long rewriteMirror(Tag tag, long current) {
        tag.setInt(KEY_MIRROR, mirror(current));
        return current;
    }
}
