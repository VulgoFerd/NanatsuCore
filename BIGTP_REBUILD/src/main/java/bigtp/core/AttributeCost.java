package bigtp.core;

/**
 * Cost of an attribute upgrade, rebuilt from the JRMCore 1.3.51 bytecode and widened to 64 bits.
 *
 * <p>The original formula ({@code JRMCoreH.attributeCostAboveLimit(int[])},
 * {@code JRMCoreH.attrCst(int,int)} and {@code JRMCoreH.attrCst(int)}) is reproduced step by step:
 *
 * <pre>
 * base  = attributeCostAboveLimit(attrs)          // sum(attrs[i] * AttributeMulti[i]), float
 * if (base &gt;= getMaxTP() || base &lt;= 0)            // original guard
 *     return mode != 0 ? 0 : getMaxTP();
 * mult  = attributeMultiplier(mode)                // 1, 10, 100 or 1000
 * cost  = 0
 * for (i = 0; i &lt; mult; i++) {                    // mult successive attribute points
 *     step = attrCst(base + i)                     // exact per-point cost of the original mod
 *     if (step == 0) return 0;                     // attribute cap reached
 *     cost += step
 * }
 * return cost
 * </pre>
 *
 * <p>The only deviation from the stock method is the accumulation itself: the original adds the
 * steps into an {@code int} and returns {@code 0} as soon as the total passes
 * {@code getMaxTP()}. That ceiling is a property of the 32-bit balance, not of the economy: with a
 * 64-bit balance the total is a real cost and is returned exactly. Every other rule (per-point
 * formula, attribute-cap stop, mode multiplier, guards) is unchanged, and the per-point value is
 * read from the unpatched original method.
 */
public final class AttributeCost {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    /** Source of the configuration values, so the pure formula can be tested offline. */
    public interface Config {
        int maxTP();

        int multiplier(int mode);

        int perPoint(int value);

        int aboveLimit(int[] attrs);
    }

    /** Runtime configuration: the live JRMCore values, read on every call. */
    private static final Config JRMCORE = new Config() {
        @Override
        public int maxTP() {
            return JinRyuu.JRMCore.JRMCoreH.getMaxTP();
        }

        @Override
        public int multiplier(int mode) {
            return JinRyuu.JRMCore.JRMCoreH.attributeMultiplier(mode);
        }

        @Override
        public int perPoint(int value) {
            return JinRyuu.JRMCore.JRMCoreH.attrCst(value);
        }

        @Override
        public int aboveLimit(int[] attrs) {
            return JinRyuu.JRMCore.JRMCoreH.attributeCostAboveLimit(attrs);
        }
    };

    /**
     * Source used by the runtime entry point.
     *
     * <p>Never replaced in production: {@link #setConfig} exists so an offline test can run the same
     * two entry points the game uses ({@code TpAccess.attrCstLong} and the cost inside
     * {@code TpAccess.spendAttrUpgrade}) against a fixed configuration.
     */
    private static Config live = JRMCORE;

    private AttributeCost() {
    }

    /** Current configuration source; used by tests to save and restore it. */
    public static Config config() {
        return live;
    }

    /** Replaces the configuration source; {@code null} restores the JRMCore values. */
    public static void setConfig(Config config) {
        live = config == null ? JRMCORE : config;
    }

    /** Exact 64-bit cost of an attribute upgrade (mode 0..3 = 1/10/100/1000 points). */
    public static long total(int[] attrs, int mode) {
        return total(attrs, mode, live);
    }

    /** Same formula against an explicit configuration; used by the comparative tests. */
    public static long total(int[] attrs, int mode, Config config) {
        int base = config.aboveLimit(attrs);
        if (base >= config.maxTP() || base <= 0) {
            return mode != 0 ? 0L : config.maxTP();
        }
        int multiplier = config.multiplier(mode);
        long cost = 0L;
        int value = base;
        for (int i = 0; i < multiplier; i++) {
            int step = config.perPoint(value);
            value++;
            if (step == 0) {
                return 0L;
            }
            cost += step;
        }
        return cost > 0L ? cost : 0L;
    }
}
