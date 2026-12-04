package bigtp.tests;

import bigtp.core.TpStore;

/** Storage rule tests. Each case is a boundary from the acceptance matrix. */
final class TpStoreTests {

    private TpStoreTests() {
    }

    static void emptyReadsZero() {
        FakeTag tag = new FakeTag();
        Assert.equal("read", 0L, TpStore.read(tag));
        Assert.isTrue("authority seeded", tag.hasLong(TpStore.KEY_AUTHORITY));
        Assert.equal("mirror", 0, tag.getInt(TpStore.KEY_MIRROR));
    }

    static void boundaryValues() {
        long[] values = {
            0L,
            1L,
            2_147_483_646L,
            2_147_483_647L,   // Integer.MAX_VALUE
            2_147_483_648L,   // first long-only value
            3_000_000_000L,
            1_000_000_000_000L,
            1_000_000_000_000_000L,
            Long.MAX_VALUE
        };
        for (long v : values) {
            FakeTag tag = new FakeTag();
            TpStore.write(tag, v);
            Assert.equal("round trip " + v, v, TpStore.read(tag));
            Assert.equal("stored " + v, v, tag.getLong(TpStore.KEY_AUTHORITY));
        }
    }

    static void migrateFromInt() {
        FakeTag tag = new FakeTag().withInt(TpStore.KEY_MIRROR, 1_500_000_000);
        Assert.equal("migrated", 1_500_000_000L, TpStore.read(tag));
        Assert.equal("authority", 1_500_000_000L, tag.getLong(TpStore.KEY_AUTHORITY));
    }

    static void migrateFromShort() {
        FakeTag tag = new FakeTag().withShort(TpStore.KEY_ANCIENT, (short) 32000);
        Assert.equal("migrated", 32000L, TpStore.read(tag));
    }

    static void migrationIdempotent() {
        FakeTag tag = new FakeTag().withInt(TpStore.KEY_MIRROR, 42);
        Assert.equal("first", 42L, TpStore.read(tag));
        TpStore.write(tag, 9_000_000_000L);
        // A stale legacy value must never override the authority on later reads.
        tag.setInt(TpStore.KEY_MIRROR, 7);
        Assert.equal("second", 9_000_000_000L, TpStore.read(tag));
    }

    static void negativeNormalises() {
        FakeTag tag = new FakeTag().withLong(TpStore.KEY_AUTHORITY, -5L);
        Assert.equal("clamped", 0L, TpStore.read(tag));
        Assert.equal("rewritten", 0L, tag.getLong(TpStore.KEY_AUTHORITY));
    }

    static void gainSaturates() {
        FakeTag tag = new FakeTag();
        TpStore.write(tag, Long.MAX_VALUE - 10);
        Assert.equal("saturated", Long.MAX_VALUE, TpStore.gain(tag, 1000));
        Assert.equal("saturated again", Long.MAX_VALUE, TpStore.gain(tag, 1));
        TpStore.write(tag, 0);
        Assert.equal("plain gain", 500L, TpStore.gain(tag, 500));
        Assert.equal("negative gain ignored", 500L, TpStore.gain(tag, -100));
    }

    static void gainCapsPerEvent() {
        // Exactly the cap is applied in full.
        FakeTag tag = new FakeTag();
        TpStore.write(tag, 0L);
        Assert.equal("cap exact", TpStore.MAX_GAIN_PER_EVENT,
                TpStore.gain(tag, TpStore.MAX_GAIN_PER_EVENT));
        // One above the cap is clamped to the cap.
        TpStore.write(tag, 0L);
        Assert.equal("cap +1", TpStore.MAX_GAIN_PER_EVENT,
                TpStore.gain(tag, TpStore.MAX_GAIN_PER_EVENT + 1));
        // A far larger request still only adds the cap.
        TpStore.write(tag, 0L);
        Assert.equal("cap huge", TpStore.MAX_GAIN_PER_EVENT,
                TpStore.gain(tag, 5_000_000_000L));
        // The accumulated balance keeps growing across events.
        TpStore.write(tag, 0L);
        TpStore.gain(tag, TpStore.MAX_GAIN_PER_EVENT);
        Assert.equal("second event", 2L * TpStore.MAX_GAIN_PER_EVENT,
                TpStore.gain(tag, TpStore.MAX_GAIN_PER_EVENT));
        // A capped event on top of an already large balance keeps growing.
        TpStore.write(tag, 9_000_000_000L);
        Assert.equal("above cap balance", 9_000_000_000L + TpStore.MAX_GAIN_PER_EVENT,
                TpStore.gain(tag, 9_000_000_000L));
        // Saturation at Long.MAX still wins over the per-event cap.
        TpStore.write(tag, Long.MAX_VALUE - 100);
        Assert.equal("saturates", Long.MAX_VALUE,
                TpStore.gain(tag, TpStore.MAX_GAIN_PER_EVENT));
        // Zero and negative deltas are still ignored.
        TpStore.write(tag, 500L);
        Assert.equal("zero ignored", 500L, TpStore.gain(tag, 0));
        Assert.equal("negative ignored", 500L, TpStore.gain(tag, -10));
    }

    static void spendFloorsAtZero() {
        FakeTag tag = new FakeTag();
        TpStore.write(tag, 100);
        Assert.equal("exact", 0L, TpStore.spend(tag, 100));
        Assert.equal("over-spend", 0L, TpStore.spend(tag, 500));
        TpStore.write(tag, 5_000_000_000L);
        Assert.equal("large spend", 4_500_000_000L, TpStore.spend(tag, 500_000_000L));
        Assert.equal("negative spend ignored", 4_500_000_000L, TpStore.spend(tag, -1));
    }

    static void mirrorSaturates() {
        Assert.equal("zero", 0, TpStore.mirror(0));
        Assert.equal("int max", Integer.MAX_VALUE, TpStore.mirror(Integer.MAX_VALUE));
        Assert.equal("above int max", Integer.MAX_VALUE, TpStore.mirror(Integer.MAX_VALUE + 1L));
        Assert.equal("long max", Integer.MAX_VALUE, TpStore.mirror(Long.MAX_VALUE));
        Assert.equal("negative", 0, TpStore.mirror(-7));
    }

    static void legacyWriteAboveIntMax() {
        FakeTag tag = new FakeTag();
        TpStore.write(tag, 5_000_000_000L);
        // A spend of 500 seen by legacy code: it read INT_MAX and writes INT_MAX - 500.
        long cost = 500L;
        int legacyValue = (int) (TpStore.mirror(5_000_000_000L) - cost);
        Assert.equal("after spend", 5_000_000_000L - cost, TpStore.applyLegacyIntWrite(tag, legacyValue));
        Assert.equal("mirror re-saturated", Integer.MAX_VALUE, tag.getInt(TpStore.KEY_MIRROR));
    }

    static void legacyWriteBelowIntMax() {
        FakeTag tag = new FakeTag();
        TpStore.write(tag, 1000L);
        Assert.equal("absolute write kept", 700L, TpStore.applyLegacyIntWrite(tag, 700));
        tag.setInt(TpStore.KEY_MIRROR, 1000);
        Assert.equal("absolute overwrite", 1000L, TpStore.applyLegacyIntWrite(tag, 1000));
    }

    static void legacyWriteDoesNotMultiply() {
        FakeTag tag = new FakeTag();
        TpStore.write(tag, 6_000_000_000L);
        int legacyValue = (int) (TpStore.mirror(6_000_000_000L) - 1000L);
        TpStore.applyLegacyIntWrite(tag, legacyValue);
        Assert.equal("only one cost applied", 6_000_000_000L - 1000L, TpStore.read(tag));
    }

    static void wrappedGainRejected() {
        FakeTag tag = new FakeTag();
        TpStore.write(tag, 6_000_000_000L);
        // A gain path added to a saturated mirror and wrapped to a negative int.
        int wrapped = Integer.MAX_VALUE + 1000; // -2147482649
        Assert.isTrue("wrapped value is negative", wrapped < 0);
        Assert.equal("balance untouched", 6_000_000_000L, TpStore.applyLegacyIntWrite(tag, wrapped));
        Assert.equal("mirror restored", Integer.MAX_VALUE, tag.getInt(TpStore.KEY_MIRROR));
    }

    static void isolation() {
        FakeTag a = new FakeTag();
        FakeTag b = new FakeTag();
        TpStore.write(a, 10_000_000_000L);
        TpStore.write(b, 5L);
        Assert.equal("a", 10_000_000_000L, TpStore.read(a));
        Assert.equal("b", 5L, TpStore.read(b));
        TpStore.spend(a, 1_000_000_000L);
        Assert.equal("a after spend", 9_000_000_000L, TpStore.read(a));
        Assert.equal("b unchanged", 5L, TpStore.read(b));
    }

    /** The legacy int field must never become the source of truth once the authority exists. */
    static void mirrorWriteCannotOverrideAuthority() {
        FakeTag tag = new FakeTag();
        TpStore.write(tag, 9_000_000_000_000_000_000L);
        tag.setInt(TpStore.KEY_MIRROR, 1_000);
        Assert.equal("authority wins over the mirror", 9_000_000_000_000_000_000L,
                TpStore.read(tag));
        Assert.equal("authority untouched", 9_000_000_000_000_000_000L,
                tag.getLong(TpStore.KEY_AUTHORITY));
    }

    static void longMaxRoundTrip() {
        FakeTag tag = new FakeTag();
        Assert.equal("write long max", Long.MAX_VALUE, TpStore.write(tag, Long.MAX_VALUE));
        Assert.equal("read long max", Long.MAX_VALUE, TpStore.read(tag));
        Assert.equal("gain stays saturated", Long.MAX_VALUE, TpStore.gain(tag, 1L));
        Assert.equal("spend one", Long.MAX_VALUE - 1L, TpStore.spend(tag, 1L));
        Assert.equal("mirror saturated", Integer.MAX_VALUE, tag.getInt(TpStore.KEY_MIRROR));
    }

    static void negativeCannotBeProduced() {
        FakeTag tag = new FakeTag();
        TpStore.write(tag, 50L);
        Assert.equal("spend above balance floors at zero", 0L, TpStore.spend(tag, 100L));
        Assert.equal("absolute negative write clamps to zero", 0L, TpStore.write(tag, -1L));
        Assert.equal("read after clamp", 0L, TpStore.read(tag));
    }

    static void unrelatedKeysPreserved() {
        FakeTag tag = new FakeTag().withInt("jrmcExp", 12345).withInt("jrmcBdy", 7);
        TpStore.write(tag, 8_000_000_000L);
        Assert.equal("other int key", 12345, tag.getInt("jrmcExp"));
        Assert.equal("other int key 2", 7, tag.getInt("jrmcBdy"));
    }
}
