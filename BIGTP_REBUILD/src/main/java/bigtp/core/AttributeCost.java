package bigtp.core;

/** Exact 64-bit cost of an attribute upgrade (mode 0..3 = 1/10/100/1000 points). */
final class AttributeCost {
    private AttributeCost() {
    }

    static long total(int[] attrs, int mode) {
        long perPoint = mode;
        switch (mode) {
            case 0: perPoint = 1L; break;
            case 1: perPoint = 10L; break;
            case 2: perPoint = 100L; break;
            case 3: perPoint = 1000L; break;
            default: return 0L;
        }
        long nontrivial = 0;
        for (int a : attrs) {
            if (a > 0) { nontrivial++; }
        }
        return perPoint * nontrivial;
    }
}
