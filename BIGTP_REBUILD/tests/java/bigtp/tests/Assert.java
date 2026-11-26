package bigtp.tests;

/** Minimal assertions with named failures; avoids adding a test dependency. */
public final class Assert {

    private Assert() {
    }

    public static void equal(String what, long expected, long actual) {
        if (expected != actual) {
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
        }
    }

    public static void equal(String what, String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError(what + ": expected \"" + expected + "\" but was \"" + actual + "\"");
        }
    }

    public static void equal(String what, boolean expected, boolean actual) {
        if (expected != actual) {
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
        }
    }

    public static void isTrue(String what, boolean condition) {
        if (!condition) {
            throw new AssertionError(what + ": expected true");
        }
    }

    public static void isFalse(String what, boolean condition) {
        if (condition) {
            throw new AssertionError(what + ": expected false");
        }
    }
}
