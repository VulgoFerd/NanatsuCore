package bigtp.tests;

import bigtp.core.TpStore;

import java.util.ArrayList;
import java.util.List;

/**
 * B1 regression tests: the previous BigTP implementation stored the 64-bit balance in
 * {@code jrmcTplong} and left {@code jrmcTpint} saturated. Reading such a save must return the
 * full long, never Integer.MAX_VALUE.
 */
final class TpMigrationTests {

    private TpMigrationTests() {
    }

    /** Reads a legacy-long save and checks value, authority, mirror and migration write-back. */
    private static void assertLegacyLong(long stored, String label) {
        FakeTag tag = new FakeTag()
                .withLong(TpStore.KEY_LEGACY_LONG, stored)
                .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        Assert.equal(label + ": read", stored, TpStore.read(tag));
        Assert.equal(label + ": authority", stored, tag.getLong(TpStore.KEY_AUTHORITY));
        Assert.equal(label + ": mirror", TpStore.mirror(stored), tag.getInt(TpStore.KEY_MIRROR));
        Assert.equal(label + ": legacy kept", stored, tag.getLong(TpStore.KEY_LEGACY_LONG));
    }

    static void legacyLongAtIntBoundary() {
        assertLegacyLong(2_147_483_648L, "2^31");
    }

    static void legacyLongAbove32Bits() {
        assertLegacyLong(4_294_967_296L, "2^32");
    }

    static void legacyLongNineQuintillion() {
        // The exact value from the audit: must NOT come back as Integer.MAX_VALUE.
        FakeTag tag = new FakeTag()
                .withLong(TpStore.KEY_LEGACY_LONG, 9_000_000_000_000_000_000L)
                .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        long read = TpStore.read(tag);
        Assert.equal("9e18: read", 9_000_000_000_000_000_000L, read);
        Assert.isTrue("9e18: not saturated", read != Integer.MAX_VALUE);
        Assert.equal("9e18: mirror", Integer.MAX_VALUE, tag.getInt(TpStore.KEY_MIRROR));
    }

    static void legacyLongMax() {
        assertLegacyLong(Long.MAX_VALUE, "long max");
    }

    static void legacyLongZero() {
        assertLegacyLong(0L, "zero");
    }

    static void legacyLongNegative() {
        FakeTag tag = new FakeTag()
                .withLong(TpStore.KEY_LEGACY_LONG, -123L)
                .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        Assert.equal("negative legacy: read", 0L, TpStore.read(tag));
        Assert.equal("negative legacy: authority", 0L, tag.getLong(TpStore.KEY_AUTHORITY));
        Assert.equal("negative legacy: mirror", 0, tag.getInt(TpStore.KEY_MIRROR));
    }

    static void onlyMirror() {
        FakeTag tag = new FakeTag().withInt(TpStore.KEY_MIRROR, 1_500_000_000);
        Assert.equal("mirror only: read", 1_500_000_000L, TpStore.read(tag));
        Assert.equal("mirror only: authority", 1_500_000_000L, tag.getLong(TpStore.KEY_AUTHORITY));
        Assert.isTrue("mirror only: no legacy long created", !tag.has(TpStore.KEY_LEGACY_LONG));
    }

    static void onlyAncientShort() {
        FakeTag tag = new FakeTag().withShort(TpStore.KEY_ANCIENT, (short) 32000);
        Assert.equal("short only: read", 32000L, TpStore.read(tag));
        Assert.equal("short only: mirror", 32000, tag.getInt(TpStore.KEY_MIRROR));
    }

    static void authorityWinsOverLegacyLong() {
        FakeTag tag = new FakeTag()
                .withLong(TpStore.KEY_AUTHORITY, 5_000_000_000L)
                .withLong(TpStore.KEY_LEGACY_LONG, 9_000_000_000_000_000_000L)
                .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        Assert.equal("authority wins: read", 5_000_000_000L, TpStore.read(tag));
        Assert.equal("authority wins: authority untouched", 5_000_000_000L,
                tag.getLong(TpStore.KEY_AUTHORITY));
    }

    static void migrationIsIdempotent() {
        FakeTag tag = new FakeTag()
                .withLong(TpStore.KEY_LEGACY_LONG, 4_294_967_296L)
                .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        Assert.equal("first read", 4_294_967_296L, TpStore.read(tag));
        Assert.equal("second read", 4_294_967_296L, TpStore.read(tag));
        // A stale legacy value must not override the authority once it exists.
        tag.setLong(TpStore.KEY_LEGACY_LONG, 1L);
        Assert.equal("third read", 4_294_967_296L, TpStore.read(tag));
        Assert.equal("authority kept", 4_294_967_296L, tag.getLong(TpStore.KEY_AUTHORITY));
    }

    static void writeAndReadAfterMigration() {
        FakeTag tag = new FakeTag()
                .withLong(TpStore.KEY_LEGACY_LONG, 9_000_000_000_000_000_000L)
                .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        TpStore.read(tag);
        Assert.equal("after gain", 9_000_000_000_000_500_000L,
                TpStore.gain(tag, 500_000L));
        Assert.equal("reread", 9_000_000_000_000_500_000L, TpStore.read(tag));
        Assert.equal("after spend", 8_999_999_999_000_500_000L,
                TpStore.spend(tag, 1_000_000_000L));
        Assert.equal("mirror still saturated", Integer.MAX_VALUE,
                tag.getInt(TpStore.KEY_MIRROR));
    }

    static void legacyLongStaysInSyncForRollback() {
        FakeTag tag = new FakeTag()
                .withLong(TpStore.KEY_LEGACY_LONG, 9_000_000_000_000_000_000L)
                .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        TpStore.read(tag);
        TpStore.spend(tag, 1_000L);
        Assert.equal("legacy long tracks the authority", 8_999_999_999_999_999_000L,
                tag.getLong(TpStore.KEY_LEGACY_LONG));
        // A world created by this implementation never grows the legacy key.
        FakeTag fresh = new FakeTag();
        TpStore.write(fresh, 7_000_000_000L);
        Assert.isTrue("fresh save has no legacy long", !fresh.has(TpStore.KEY_LEGACY_LONG));
    }

    static void wrongTypeLegacyLongIsRejected() {
        FakeTag tag = new FakeTag()
                .withInt(TpStore.KEY_LEGACY_LONG, 4242)   // TAG_Int, not TAG_Long
                .withInt(TpStore.KEY_MIRROR, 100);
        List<String> warnings = new ArrayList<String>();
        TpStore.setDiagnostics(new TpStore.Diagnostics() {
            @Override
            public void warn(String message) {
                warnings.add(message);
            }
        });
        try {
            Assert.equal("wrong type: falls back to mirror", 100L, TpStore.read(tag));
            Assert.isTrue("wrong type: diagnostic emitted", warnings.size() == 1);
            Assert.isTrue("wrong type: diagnostic names the key",
                    warnings.get(0).contains(TpStore.KEY_LEGACY_LONG));
        } finally {
            TpStore.setDiagnostics(null);
        }
    }

    static void wrongTypeAuthorityIsRejected() {
        FakeTag tag = new FakeTag()
                .withInt(TpStore.KEY_AUTHORITY, 77)       // must be TAG_Long
                .withLong(TpStore.KEY_LEGACY_LONG, 5_000_000_000L)
                .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        List<String> warnings = new ArrayList<String>();
        TpStore.setDiagnostics(new TpStore.Diagnostics() {
            @Override
            public void warn(String message) {
                warnings.add(message);
            }
        });
        try {
            Assert.equal("authority wrong type: legacy long wins", 5_000_000_000L,
                    TpStore.read(tag));
            Assert.isTrue("authority wrong type: diagnostic emitted", warnings.size() == 1);
        } finally {
            TpStore.setDiagnostics(null);
        }
    }

    static void diagnosticsSilentOnHealthyMigration() {
        List<String> warnings = new ArrayList<String>();
        TpStore.setDiagnostics(new TpStore.Diagnostics() {
            @Override
            public void warn(String message) {
                warnings.add(message);
            }
        });
        try {
            FakeTag tag = new FakeTag()
                    .withLong(TpStore.KEY_LEGACY_LONG, 9_000_000_000_000_000_000L)
                    .withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
            TpStore.read(tag);
            Assert.isTrue("no diagnostic on a healthy save", warnings.isEmpty());
        } finally {
            TpStore.setDiagnostics(null);
        }
    }
}
