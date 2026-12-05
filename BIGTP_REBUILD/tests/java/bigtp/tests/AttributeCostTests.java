package bigtp.tests;

import bigtp.core.AttributeCost;

/**
 * Compares the 64-bit attribute cost with a transcription of the original JRMCore 1.3.51
 * bytecode ({@code attributeCostAboveLimit}, {@code attrCst(int,int)}, {@code attrCst(int)}).
 *
 * <p>The reference below is written from the disassembly, with the original {@code int}
 * arithmetic and the original {@code > getMaxTP()} refusal. That refusal is the only rule the
 * rebuild drops: it belongs to the 32-bit balance, so a cost above the old ceiling is now returned
 * exactly instead of collapsing to zero. Everywhere else the numbers must be identical.
 */
final class AttributeCostTests {

    private static final int MAX_TP = 2000000000;

    /** Configuration matching the shipped {@code jinryuujrmcore.cfg} of the test server. */
    private static final Config LIVE = new Config(MAX_TP, 180000, 0.75f, 0.5, 140, 16);

    private AttributeCostTests() {
    }

    static void matchesTheOriginalFormulaInsideTheIntRange() {
        Config cfg = LIVE;
        int[][] cases = {
            {0, 0, 0, 0, 0, 0},
            {1, 0, 0, 0, 0, 0},
            {10, 10, 10, 10, 10, 10},
            {100, 50, 0, 0, 0, 0},
            {139, 0, 0, 0, 0, 0},
            {140, 0, 0, 0, 0, 0},
            {141, 0, 0, 0, 0, 0},
            {1000, 2000, 3000, 4, 5, 6},
            {50000, 50000, 50000, 0, 0, 0},
            {30000, 30000, 30000, 30000, 30000, 30000},
            {40000, 0, 0, 0, 0, 0},
        };
        for (int[] attrs : cases) {
            for (int mode = 0; mode <= 4; mode++) {
                int stock = stockTotal(attrs, mode, cfg);
                long rebuilt = AttributeCost.total(attrs, mode, cfg);
                if (stock > 0) {
                    if (rebuilt != stock) {
                        throw new AssertionError("attrs=" + java.util.Arrays.toString(attrs)
                                + " mode=" + mode + ": rebuilt=" + rebuilt + ", stock=" + stock);
                    }
                } else {
                    long exact = exactTotal(attrs, mode, cfg);
                    long expected = exact > cfg.maxTP ? exact : 0L;
                    if (rebuilt != expected) {
                        throw new AssertionError("attrs=" + java.util.Arrays.toString(attrs)
                                + " mode=" + mode + ": rebuilt=" + rebuilt + ", expected=" + expected);
                    }
                }
            }
        }
    }

    /** x1000 above the old ceiling must return the exact sum, not zero. */
    static void returnsTheExactCostAboveTheIntCeiling() {
        // A costly configuration (5000 TP per attribute point) so that 1000 points pass 2e9.
        Config cfg = new Config(MAX_TP, 180000, 0.75f, 5000.0, 140, 16);
        int[] attrs = {30000, 30000, 30000, 30000, 30000, 30000};
        long exact = exactTotal(attrs, 3, cfg);
        if (exact <= MAX_TP) {
            throw new AssertionError("test fixture does not exceed the ceiling: " + exact);
        }
        if (stockTotal(attrs, 3, cfg) != 0) {
            throw new AssertionError("stock is expected to refuse this upgrade");
        }
        long rebuilt = AttributeCost.total(attrs, 3, cfg);
        if (rebuilt != exact) {
            throw new AssertionError("x1000 cost: rebuilt=" + rebuilt + ", exact=" + exact);
        }
        // Independent arithmetic: 1000 successive points starting at base 135000.
        long manual = 0L;
        for (int i = 0; i < 1000; i++) {
            manual += origPerPoint(135000 + i, cfg);
        }
        if (rebuilt != manual) {
            throw new AssertionError("x1000 cost: rebuilt=" + rebuilt + ", manual=" + manual);
        }
    }

    /** The x1000 upgrade must not overflow: 1000 points of a huge cost stay positive and exact. */
    static void largeTotalsStayPositiveAndExact() {
        Config cfg = new Config(MAX_TP, 1000000000, 1.0f, 1000.0, 0, 16);
        int[] attrs = {400000, 0, 0, 0, 0, 0};
        long exact = exactTotal(attrs, 3, cfg);
        long rebuilt = AttributeCost.total(attrs, 3, cfg);
        if (rebuilt <= MAX_TP) {
            throw new AssertionError("expected a cost above the int ceiling, got " + rebuilt);
        }
        if (rebuilt != exact) {
            throw new AssertionError("rebuilt=" + rebuilt + ", exact=" + exact);
        }
    }

    /** Mode 0 on a base outside the valid range returns the original ceiling, as in the stock code. */
    static void preservesTheOriginalGuards() {
        Config cfg = LIVE;
        int[] zero = {0, 0, 0, 0, 0, 0};
        if (AttributeCost.total(zero, 0, cfg) != MAX_TP) {
            throw new AssertionError("empty attributes, mode 0 must return getMaxTP()");
        }
        if (AttributeCost.total(zero, 1, cfg) != 0L) {
            throw new AssertionError("empty attributes, mode 1 must return 0");
        }
        // Base 135000 is past "Attribute Maximum x 6" (limit 1000 => 6000): the per-point
        // function returns 0, so the whole upgrade is refused, exactly like the stock code.
        Config capped = new Config(MAX_TP, 1000, 0.75f, 0.5, 140, 16);
        int[] atCap = {30000, 30000, 30000, 30000, 30000, 30000};
        if (AttributeCost.total(atCap, 0, capped) != 0L || AttributeCost.total(atCap, 3, capped) != 0L) {
            throw new AssertionError("attribute cap must return 0");
        }
    }

    // ------------------------------------------------------- reference implementations

    /** Verbatim transcription of JRMCoreH.attrCst(int[],int) and its helpers, in int. */
    private static int stockTotal(int[] attrs, int mode, Config cfg) {
        int base = stockAboveLimit(attrs, cfg);
        if (base >= cfg.maxTP || base <= 0) {
            return mode != 0 ? 0 : cfg.maxTP;
        }
        int multiplier = cfg.multiplier(mode);
        int total = 0;
        int value = base;
        for (int i = 0; i < multiplier; i++) {
            int step = origPerPoint(value, cfg);
            value++;
            if (step == 0) {
                return 0;
            }
            total += step; // original int accumulation: this is what overflowed
        }
        if (total <= 0) {
            return 0;
        }
        return total > cfg.maxTP ? 0 : total;
    }

    /** Same loop with 64-bit accumulation and without the int-ceiling refusal. */
    private static long exactTotal(int[] attrs, int mode, Config cfg) {
        int base = stockAboveLimit(attrs, cfg);
        if (base >= cfg.maxTP || base <= 0) {
            return mode != 0 ? 0L : cfg.maxTP;
        }
        int multiplier = cfg.multiplier(mode);
        long total = 0L;
        int value = base;
        for (int i = 0; i < multiplier; i++) {
            int step = origPerPoint(value, cfg);
            value++;
            if (step == 0) {
                return 0L;
            }
            total += step;
        }
        return total > 0L ? total : 0L;
    }

    private static int stockAboveLimit(int[] attrs, Config cfg) {
        float sum = 0f;
        for (int i = 0; i < 6; i++) {
            if (cfg.attributeMulti[i] > 0f) {
                sum += attrs[i] * cfg.attributeMulti[i];
                if (sum >= cfg.maxTP || sum <= 0f) {
                    return cfg.maxTP;
                }
            }
        }
        return (int) sum;
    }

    private static int origPerPoint(int value, Config cfg) {
        if (value >= cfg.limit * 6) {
            return 0;
        }
        int scaled = (int) (value * cfg.atcm);
        int minus = cfg.startMinus - value;
        if (minus < 0) {
            minus = 0;
        }
        int cost = scaled - minus;
        if (cost < cfg.min) {
            cost = cfg.min;
        } else if (cost > cfg.maxTP) {
            cost = cfg.maxTP;
        }
        return cost;
    }

    private static final class Config implements AttributeCost.Config {
        final int maxTP;
        final int limit;
        final float[] attributeMulti = new float[6];
        final double atcm;
        final int startMinus;
        final int min;

        Config(int maxTP, int limit, float multi, double atcm, int startMinus, int min) {
            this.maxTP = maxTP;
            this.limit = limit;
            this.atcm = atcm;
            this.startMinus = startMinus;
            this.min = min;
            for (int i = 0; i < 6; i++) {
                attributeMulti[i] = multi;
            }
        }

        @Override
        public int maxTP() {
            return maxTP;
        }

        @Override
        public int multiplier(int mode) {
            switch (mode) {
                case 1:
                    return 10;
                case 2:
                    return 100;
                case 3:
                    return 1000;
                default:
                    return 1;
            }
        }

        @Override
        public int perPoint(int value) {
            return origPerPoint(value, this);
        }

        @Override
        public int aboveLimit(int[] attrs) {
            return stockAboveLimit(attrs, this);
        }
    }
}
