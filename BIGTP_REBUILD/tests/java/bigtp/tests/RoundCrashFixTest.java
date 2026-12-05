package bigtp.tests;

import java.math.BigDecimal;

import bigtp.core.SafeRound;

/**
 * Offline checks of the rounding helper that now backs {@code JRMCoreH.round}.
 *
 * <p>These exercise the helper itself. The proof that the <em>shipped</em> {@code JRMCoreH.round}
 * calls it lives in {@link RoundBytecodeTest}, which runs against the generated JAR.
 */
final class RoundCrashFixTest {

    private RoundCrashFixTest() {
    }

    /** The one input class that used to crash: division by zero yields a non-finite double. */
    static void nonFiniteValuesDoNotThrow() {
        if (!Double.isInfinite(SafeRound.round(Double.POSITIVE_INFINITY, 2, 4))) {
            throw new AssertionError("round(+Inf) changed the value");
        }
        if (!Double.isInfinite(SafeRound.round(Double.NEGATIVE_INFINITY, 2, 4))) {
            throw new AssertionError("round(-Inf) changed the value");
        }
        if (!Double.isNaN(SafeRound.round(Double.NaN, 1, 4))) {
            throw new AssertionError("round(NaN) changed the value");
        }
        if (!Float.isInfinite(SafeRound.round(Float.POSITIVE_INFINITY, 2, 4))) {
            throw new AssertionError("round(float +Inf) changed the value");
        }
        if (!Float.isNaN(SafeRound.round(Float.NaN, 1, 4))) {
            throw new AssertionError("round(float NaN) changed the value");
        }
    }

    /** For every finite value the result must be exactly the stock BigDecimal(String) result. */
    static void finiteValuesMatchTheStockImplementation() {
        double[] values = {0.0, -0.0, 1.0, 0.0001, 0.145, 1.005, 1234.567, 9999999.5,
            1.0E7, 4294970330.0, -4294970330.0, 1.7976931348623157E308, -1.5};
        int[] scales = {0, 1, 2, 3, 6};
        int[] modes = {0, 1, 2, 3, 4, 5, 6, 7};
        for (double v : values) {
            for (int scale : scales) {
                for (int mode : modes) {
                    double expected;
                    try {
                        expected = new BigDecimal(Double.toString(v)).setScale(scale, mode).doubleValue();
                    } catch (ArithmeticException | IllegalArgumentException e) {
                        continue; // both implementations must agree on refusing it
                    }
                    double got = SafeRound.round(v, scale, mode);
                    if (Double.compare(expected, got) != 0) {
                        throw new AssertionError("round(" + v + "," + scale + "," + mode + ") = " + got
                                + ", stock gives " + expected);
                    }
                }
            }
        }
    }

    /** Same equivalence for the float overload. */
    static void finiteFloatsMatchTheStockImplementation() {
        float[] values = {0.0f, 0.0001f, 0.145f, 1234.567f, 1.0E7f, -2.5f, Float.MAX_VALUE};
        int[] scales = {0, 1, 2, 4};
        int[] modes = {0, 2, 4, 7};
        for (float v : values) {
            for (int scale : scales) {
                for (int mode : modes) {
                    float expected;
                    try {
                        expected = new BigDecimal(Float.toString(v)).setScale(scale, mode).floatValue();
                    } catch (ArithmeticException | IllegalArgumentException e) {
                        continue;
                    }
                    float got = SafeRound.round(v, scale, mode);
                    if (Float.compare(expected, got) != 0) {
                        throw new AssertionError("round(" + v + "f," + scale + "," + mode + ") = " + got
                                + ", stock gives " + expected);
                    }
                }
            }
        }
    }
}
