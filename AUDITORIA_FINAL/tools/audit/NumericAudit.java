package audit;

import bigtp.core.TpStore;
import bigtp.tests.FakeTag;

/**
 * Matriz numérica obrigatória da auditoria. Executa as regras reais de TpStore
 * (as mesmas classes empacotadas nos JARs) sobre um Tag em memória.
 * Somente leitura do código: não altera nada do projeto.
 */
public final class NumericAudit {

    public static void main(String[] args) {
        long[] values = {
                0L,
                1L,
                2147483646L,
                2147483647L,
                2147483648L,
                4294967296L,
                1000000000000L,
                9000000000000000000L,
                Long.MAX_VALUE
        };
        System.out.println("== ROUND-TRIP write/read (valor -> gravado -> lido -> espelho) ==");
        for (long v : values) {
            FakeTag t = new FakeTag();
            long written = TpStore.write(t, v);
            long read = TpStore.read(t);
            System.out.println("in=" + v + " write=" + written + " read=" + read
                    + " mirror=" + TpStore.mirror(written) + " exact=" + (read == v));
        }

        System.out.println("== OPERACOES NOS LIMITES ==");
        FakeTag a = new FakeTag();
        TpStore.write(a, Long.MAX_VALUE - 5);
        long g = TpStore.gain(a, 1000);
        System.out.println("gain(Long.MAX-5, +1000) = " + g + " saturated=" + (g == Long.MAX_VALUE));

        FakeTag b = new FakeTag();
        TpStore.write(b, 0);
        System.out.println("gain(0, +5000000000) = " + TpStore.gain(b, 5000000000L)
                + " (cap por evento 2000000000)");

        FakeTag c = new FakeTag();
        TpStore.write(c, 100);
        System.out.println("spend(100, 500) = " + TpStore.spend(c, 500) + " (piso 0)");

        FakeTag d = new FakeTag();
        TpStore.write(d, 100);
        System.out.println("spend(100, -50) = " + TpStore.spend(d, -50) + " (delta negativo ignorado)");

        FakeTag e = new FakeTag();
        TpStore.write(e, 100);
        System.out.println("gain(100, -50) = " + TpStore.gain(e, -50) + " (delta negativo ignorado)");

        FakeTag f = new FakeTag();
        TpStore.write(f, 9000000000000000000L);
        long legacySpend = TpStore.applyLegacyIntWrite(f, Integer.MAX_VALUE - 1000);
        System.out.println("legacyIntWrite(mirror MAX - 1000) saldo 9e18 -> " + legacySpend
                + " delta=" + (9000000000000000000L - legacySpend));

        FakeTag h = new FakeTag();
        TpStore.write(h, 9000000000000000000L);
        long wrapped = TpStore.applyLegacyIntWrite(h, Integer.MIN_VALUE + 5);
        System.out.println("legacyIntWrite(wrap negativo) saldo 9e18 -> " + wrapped
                + " preserved=" + (wrapped == 9000000000000000000L));

        FakeTag i = new FakeTag();
        i.withLong(TpStore.KEY_AUTHORITY, -123L);
        System.out.println("read(autoridade negativa -123) -> " + TpStore.read(i)
                + " mirror=" + i.getInt(TpStore.KEY_MIRROR));

        System.out.println("addSaturated(Long.MAX, 1) = " + TpStore.addSaturated(Long.MAX_VALUE, 1));
        System.out.println("addSaturated(0, -1) = " + TpStore.addSaturated(0L, -1L));
        System.out.println("addSaturated(Long.MAX, Long.MAX) = "
                + TpStore.addSaturated(Long.MAX_VALUE, Long.MAX_VALUE));
        System.out.println("clamp(-5) = " + TpStore.clamp(-5L));
        System.out.println("mirror(Long.MAX) = " + TpStore.mirror(Long.MAX_VALUE));
    }
}
