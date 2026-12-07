package bigtp.core;

import java.math.BigDecimal;

/**
 * Safe replacements for {@code JRMCoreH.round(double,int,int)} and its float twin.
 *
 * <p>The stock methods do {@code new BigDecimal(Double.toString(v))}. That constructor rejects
 * {@code "Infinity"} and {@code "NaN"}, so any caller that divides by zero (the NPC stat sheet
 * divides the attribute level by {@code attrs[2]}) crashes the client with
 * {@code NumberFormatException}. The patcher rewrites both methods to call this class.
 *
 * <p>Every finite value takes the exact same path as before ({@code BigDecimal(String)}), so the
 * rounding result is bit-for-bit identical. Only non-finite inputs change: they are returned
 * unchanged, because they have no rounded representation.
 */
public final class SafeRound {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    private SafeRound() {
    }

    public static double round(double value, int scale, int mode) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return value;
        }
        return new BigDecimal(Double.toString(value)).setScale(scale, mode).doubleValue();
    }

    public static float round(float value, int scale, int mode) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return value;
        }
        return new BigDecimal(Float.toString(value)).setScale(scale, mode).floatValue();
    }
}
