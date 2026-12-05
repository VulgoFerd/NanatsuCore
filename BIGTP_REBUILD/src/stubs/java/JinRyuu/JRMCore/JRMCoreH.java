package JinRyuu.JRMCore;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Compile-time stub of JRMCore 1.3.51 {@code JRMCoreH}.
 *
 * <p>Only the members the BigTP runtime calls are declared. The real class ships inside
 * JRMCore-v1.3.51.jar; this stub is never packaged.
 */
public class JRMCoreH {

    public static NBTTagCompound nbt(Entity entity, String compound) {
        throw new UnsupportedOperationException("stub");
    }

    public static int getInt(EntityPlayer player, String key) {
        throw new UnsupportedOperationException("stub");
    }

    public static void setInt(int value, EntityPlayer player, String key) {
        throw new UnsupportedOperationException("stub");
    }

    /** 64-bit stat push added by the BigTP rebuild patcher. */
    public static void Stats2L(EntityPlayer player, long tp, int curExp, byte align, int[] attrs) {
        throw new UnsupportedOperationException("stub");
    }

    public static int[] PlyrAttrbts(EntityPlayer player) {
        throw new UnsupportedOperationException("stub");
    }

    public static int getMaxTP() {
        return 2000000000;
    }

    public static int checkLimit() {
        throw new UnsupportedOperationException("stub");
    }

    public static int attributeMultiplier(int mode) {
        return 1;
    }

    public static int attributeCostAboveLimit(int[] attrs) {
        return 0;
    }

    public static int attrCst(int value) {
        return 0;
    }

    public static int attrCst(int[] attrs, int mode) {
        return 0;
    }

    /**
     * Stub of the stock {@code round(double,int,int)}. Never packaged: the real method is rewritten
     * by {@code TpPatcher} to call {@code bigtp.core.SafeRound}, and the regression test that
     * matters runs on the bytecode extracted from the generated JAR, not on this stub.
     */
    public static double round(double v, int scale, int mode) {
        throw new UnsupportedOperationException("stub");
    }
}
