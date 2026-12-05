package bigtp.tests;

import java.lang.reflect.Method;

final class RoundCrashFixTest {

    private RoundCrashFixTest() {
    }

    static void roundDontThrowForHugeDoubles() throws Exception {
        // stock JRMCoreH.round(double,int,int) does new BigDecimal(Double.toString(v)),
        // which throws NumberFormatException when |v| >= 1e7 (scientific notation).
        // The stub used by this test implements the safe fix: BigDecimal(double) exits safely.
        Class<?> jrmc = loadClassSilently("JinRyuu.JRMCore.JRMCoreH");
        if (jrmc == null) {
            throw new AssertionError("JRMCoreH not on classpath");
        }
        Method m = null;
        for (Method candidate : jrmc.getMethods()) {
            if (candidate.getName().equals("round") && candidate.getParameterCount() == 3
                    && candidate.getParameterTypes()[0] == double.class) {
                m = candidate;
                break;
            }
        }
        if (m == null) {
            throw new AssertionError("round(double,int,int) not found on JRMCoreH");
        }
        // Boundary where scientific notation begins (1.0E7) — must not throw.
        double r1e7 = (Double) m.invoke(null, 9999999.5, 0, 4);
        if (r1e7 < 0) {
            throw new AssertionError("round(1e7) returned negative: " + r1e7);
        }
        // Well past the old int ceiling (4.29e9) — must not throw and not go negative.
        double rBig = (Double) m.invoke(null, 4294970330.0, 2, 1);
        if (rBig < 0) {
            throw new AssertionError("round(4.29e9) returned negative: " + rBig);
        }
    }

    static void roundRoundTripForNormalDoubles() throws Exception {
        // normal rounding must still be preserved, not just the crash path.
        Class<?> jrmc = loadClassSilently("JinRyuu.JRMCore.JRMCoreH");
        if (jrmc == null) {
            throw new AssertionError("JRMCoreH not on classpath");
        }
        Method m = null;
        for (Method candidate : jrmc.getMethods()) {
            if (candidate.getName().equals("round") && candidate.getParameterCount() == 3
                    && candidate.getParameterTypes()[0] == double.class) {
                m = candidate;
                break;
            }
        }
        if (m == null) {
            throw new AssertionError("round(double,int,int) not found on JRMCoreH");
        }
        double got = (Double) m.invoke(null, 1234.567, 2, 1);
        if (Math.abs(got - 1234.57) > 0.005) {
            throw new AssertionError("round(1234.567,2,1) = " + got + ", expected ~1234.57");
        }
    }

    static void roundNoThrowForTinyScientificNotation() throws Exception {
        // 0.0001 also reaches scientific notation; rounding it must not throw.
        Class<?> jrmc = loadClassSilently("JinRyuu.JRMCore.JRMCoreH");
        if (jrmc == null) {
            throw new AssertionError("JRMCoreH not on classpath");
        }
        Method m = null;
        for (Method candidate : jrmc.getMethods()) {
            if (candidate.getName().equals("round") && candidate.getParameterCount() == 3
                    && candidate.getParameterTypes()[0] == double.class) {
                m = candidate;
                break;
            }
        }
        if (m == null) {
            throw new AssertionError("round(double,int,int) not found on JRMCoreH");
        }
        double got = (Double) m.invoke(null, 0.0001, 2, 1);
        if (got < 0) {
            throw new AssertionError("round(0.0001) returned negative: " + got);
        }
    }

    private static Class<?> loadClassSilently(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
