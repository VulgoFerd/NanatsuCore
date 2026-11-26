package bigtp.core;

import JinRyuu.JRMCore.JRMCoreH;

/**
 * 64-bit attribute-upgrade cost.
 *
 * <p>Mirrors {@code JRMCoreH.attrCst(int[], int)} but accumulates in {@code long}. The stock
 * method sums the per-point costs in an {@code int} and returns 0 when the total overflows or
 * exceeds {@code getMaxTP()}; for the "x1000" upgrade button that always happens, so
 * {@code JRMCorePacHanS.handleUpgrade} treated the upgrade as unaffordable and did nothing.
 */
final class AttributeCost {

    private AttributeCost() {
    }

    /**
     * Total cost of buying {@code 1, 10, 100 or 1000} attribute points (mode 0..3).
     *
     * @return a positive cost, or 0 when the upgrade is not allowed (cap reached, no config)
     */
    static long total(int[] attrs, int mode) {
        int base;
        try {
            base = JRMCoreH.attributeCostAboveLimit(attrs);
        } catch (Throwable t) {
            return 0L;
        }
        int steps = JRMCoreH.attributeMultiplier(mode);
        if (steps <= 0) {
            return 0L;
        }
        if (base >= JRMCoreH.getMaxTP() || base <= 0) {
            return mode == 0 ? JRMCoreH.getMaxTP() : 0L;
        }
        long total = 0L;
        int value = base;
        for (int i = 0; i < steps; i++) {
            value++;
            int cost = JRMCoreH.attrCst(value);
            if (cost == 0) {
                return 0L;
            }
            total += cost;
            if (total < 0L) {
                return 0L;
            }
        }
        return total > 0L ? total : 0L;
    }
}
