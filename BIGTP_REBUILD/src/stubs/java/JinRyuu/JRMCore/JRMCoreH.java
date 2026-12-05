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
        return Integer.MAX_VALUE;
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
     * Stub for the offline RoundCrashFixTest that ships the patched {@code round(double,int,int)}
     * contract. The real implementation lives in JRMCore-v1.3.51.jar and is not packaged here.
     *
     * <p>The stock JRMCoreH.round(double,int,int) does
     * {@code new BigDecimal(Double.toString(v))}, which throws
     * {@link NumberFormatException} whenever {@code Double.toString} switches to scientific
     * notation at {@code |v| >= 1e7}. The stub used by the test uses the safe path and is the
     * reference for the regression test.
     */
    public static double round(double v, int scale, int mode) {
        return new java.math.BigDecimal(v)
                .setScale(scale, mode == 2 ? java.math.RoundingMode.DOWN : java.math.RoundingMode.HALF_UP)
                .doubleValue();
    }
}
