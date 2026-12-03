package bigtp.tests;

import bigtp.core.TpAccess;
import bigtp.core.TpStore;
import net.minecraft.nbt.NBTTagCompound;

import java.util.UUID;

/** Tests for the bytecode-facing facade, exercised against the functional NBT stub. */
final class TpAccessTests {

    private TpAccessTests() {
    }

    static void setCompatForwards() {
        NBTTagCompound nbt = new NBTTagCompound();
        TpAccess.setCompat(nbt, "jrmcExp", 9000);
        Assert.equal("forwarded value", 9000, nbt.func_74762_e("jrmcExp"));
        Assert.equal("no TP authority created", 0L, nbt.func_74763_f(TpStore.KEY_AUTHORITY));
    }

    static void setCompatAppliesDelta() {
        NBTTagCompound nbt = new NBTTagCompound();
        TpAccess.set(nbt, 10_000_000_000L);
        // Legacy spend site: reads the mirror (INT_MAX) and writes INT_MAX - cost.
        int legacy = TpStore.mirror(10_000_000_000L) - 250_000_000;
        TpAccess.setCompat(nbt, TpStore.KEY_MIRROR, legacy);
        Assert.equal("authority after legacy spend", 9_750_000_000L, TpAccess.read(nbt));
        Assert.equal("mirror saturated", Integer.MAX_VALUE, nbt.func_74762_e(TpStore.KEY_MIRROR));
    }

    static void forgetReleasesTrackedState() {
        UUID id = UUID.randomUUID();
        TpAccess.flagForSync(id);
        Assert.equal("tracked after flag", 1, TpAccess.trackedPlayers());
        Assert.isTrue("pending push consumed", TpAccess.consumeSyncRequest(id));
        Assert.isTrue("pending push consumed only once", !TpAccess.consumeSyncRequest(id));
        TpAccess.forget(id);
        Assert.equal("tracked after forget", 0, TpAccess.trackedPlayers());
    }

    static void staleStateExpires() {
        UUID id = UUID.randomUUID();
        TpAccess.flagForSync(id);
        Assert.equal("fresh entries are kept", 0,
                TpAccess.expireStale(System.currentTimeMillis()));
        Assert.equal("stale entries are removed", 1,
                TpAccess.expireStale(System.currentTimeMillis() + 11L * 60L * 1000L));
        Assert.equal("nothing tracked after expiry", 0, TpAccess.trackedPlayers());
    }

    static void readIntSaturates() {
        NBTTagCompound nbt = new NBTTagCompound();
        TpAccess.set(nbt, 42L);
        Assert.equal("small", 42, TpAccess.readInt(nbt));
        TpAccess.set(nbt, 7_000_000_000L);
        Assert.equal("large", Integer.MAX_VALUE, TpAccess.readInt(nbt));
        Assert.equal("long view", 7_000_000_000L, TpAccess.read(nbt));
    }
}
