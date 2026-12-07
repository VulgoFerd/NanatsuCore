package bigtp.core;

/**
 * Authoritative TP storage rules.
 *
 * <p>Design summary:
 * <ul>
 *   <li>{@link #KEY_AUTHORITY} (NBT TAG_Long) holds the authoritative balance.</li>
 *   <li>{@link #KEY_LEGACY_LONG} (NBT TAG_Long) is the field written by the previous BigTP
 *       implementation ({@code jrmcTplong}). It is read once, when the current authority does
 *       not exist yet, and then kept in sync so an emergency rollback does not lose TP.</li>
 *   <li>{@link #KEY_MIRROR} (NBT TAG_Int) is the legacy field every original JRMCore code
 *       path reads. It is kept saturated at {@link Integer#MAX_VALUE} and never carries
 *       authority.</li>
 *   <li>{@link #KEY_ANCIENT} (NBT TAG_Short) is the pre-1.3 field migrated by JRMCore itself;
 *       it is honoured only when none of the newer keys exist.</li>
 * </ul>
 *
 * <p>The balance is always in {@code [0, Long.MAX_VALUE]}. Negative balances are clamped to
 * zero because the original game treats TP as an unsigned quantity (a spend that cannot be
 * paid is refused, never applied as a negative balance).
 *
 * <p>Read precedence: {@link #KEY_AUTHORITY} → {@link #KEY_LEGACY_LONG} → {@link #KEY_MIRROR}
 * → {@link #KEY_ANCIENT} → zero. Every key is type-checked first: {@code getLong} returns 0
 * for a tag of the wrong type, which would silently look like a legitimate balance.
 */
public final class TpStore {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    /** Authoritative 64-bit balance of this implementation. */
    public static final String KEY_AUTHORITY = "jrmcTpL";
    /** 64-bit balance written by the previous BigTP implementation. Migration source. */
    public static final String KEY_LEGACY_LONG = "jrmcTplong";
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

    /** Receives explicit diagnostics about conflicting or unexpected NBT shapes. */
    public interface Diagnostics {
        void warn(String message);
    }

    private static final Diagnostics NO_DIAGNOSTICS = new Diagnostics() {
        @Override
        public void warn(String message) {
            // Diagnostics must never break gameplay or tests.
        }
    };

    private static volatile Diagnostics diagnostics = NO_DIAGNOSTICS;

    private TpStore() {
    }

    /**
     * Installs the diagnostic sink. Wrong-typed or conflicting TP keys are reported here instead
     * of being silently reinterpreted.
     */
    public static void setDiagnostics(Diagnostics sink) {
        diagnostics = sink == null ? NO_DIAGNOSTICS : sink;
    }

    private static void warn(String message) {
        try {
            diagnostics.warn(message);
        } catch (RuntimeException ignored) {
            // A broken sink must never break the caller.
        }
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
     * <p>Migration is idempotent: once {@link #KEY_AUTHORITY} exists (and is a real TAG_Long)
     * it is the only source.
     */
    public static long read(Tag tag) {
        if (tag.has(KEY_AUTHORITY)) {
            byte type = tag.type(KEY_AUTHORITY);
            if (type == Tag.TYPE_LONG) {
                long value = tag.getLong(KEY_AUTHORITY);
                if (value < MIN) {
                    warn("conflict: " + KEY_AUTHORITY + " held " + value
                            + "; clamped to 0 and mirror rewritten");
                    tag.setLong(KEY_AUTHORITY, MIN);
                    tag.setInt(KEY_MIRROR, mirror(MIN));
                    return MIN;
                }
                return value;
            }
            warn("conflict: " + KEY_AUTHORITY + " has NBT type " + type
                    + " (expected TAG_Long=4); falling back to the newer legacy keys");
        }
        return migrate(tag);
    }

    /**
     * Migrates the first valid legacy representation found, in the documented precedence, and
     * writes the authority plus the 32-bit mirror.
     */
    private static long migrate(Tag tag) {
        boolean found = false;
        long migrated = 0L;

        if (tag.has(KEY_LEGACY_LONG)) {
            byte type = tag.type(KEY_LEGACY_LONG);
            if (type == Tag.TYPE_LONG) {
                migrated = tag.getLong(KEY_LEGACY_LONG);
                found = true;
                if (migrated < MIN) {
                    warn("conflict: " + KEY_LEGACY_LONG + " held " + migrated
                            + "; clamped to 0 during migration");
                    migrated = MIN;
                }
            } else {
                warn("conflict: " + KEY_LEGACY_LONG + " has NBT type " + type
                        + " (expected TAG_Long=4); ignored, falling back to " + KEY_MIRROR);
            }
        }

        if (!found && tag.has(KEY_MIRROR)) {
            byte type = tag.type(KEY_MIRROR);
            if (type == Tag.TYPE_INT) {
                migrated = tag.getInt(KEY_MIRROR);
                found = true;
            } else {
                warn("conflict: " + KEY_MIRROR + " has NBT type " + type
                        + " (expected TAG_Int=3); ignored, falling back to " + KEY_ANCIENT);
            }
        }

        if (!found && tag.has(KEY_ANCIENT)) {
            byte type = tag.type(KEY_ANCIENT);
            if (type == Tag.TYPE_SHORT) {
                migrated = tag.getShort(KEY_ANCIENT);
                found = true;
            } else {
                warn("conflict: " + KEY_ANCIENT + " has NBT type " + type
                        + " (expected TAG_Short=2); ignored");
            }
        }

        if (!found) {
            migrated = 0L;
        }
        if (migrated < MIN) {
            migrated = MIN;
        }
        return write(tag, migrated);
    }

    /** Writes an absolute balance, keeping the legacy mirror and in-sync rollback key current. */
    public static long write(Tag tag, long value) {
        long clamped = clamp(value);
        tag.setLong(KEY_AUTHORITY, clamped);
        tag.setInt(KEY_MIRROR, mirror(clamped));
        syncLegacyLong(tag, clamped);
        return clamped;
    }

    /**
     * Keeps {@link #KEY_LEGACY_LONG} equal to the authority, but only when the key already
     * exists as a TAG_Long (i.e. the save came from the previous implementation).
     *
     * <p>Without this, the old field would freeze at its migration-time value and an emergency
     * rollback would silently restore stale TP. Saves created by this implementation never get
     * the key, so nothing is added to clean worlds.
     */
    private static void syncLegacyLong(Tag tag, long value) {
        if (!tag.has(KEY_LEGACY_LONG)) {
            return;
        }
        if (tag.type(KEY_LEGACY_LONG) != Tag.TYPE_LONG) {
            return;
        }
        if (tag.getLong(KEY_LEGACY_LONG) == value) {
            return;
        }
        tag.setLong(KEY_LEGACY_LONG, value);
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
