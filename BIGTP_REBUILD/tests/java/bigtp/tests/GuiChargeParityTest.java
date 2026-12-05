package bigtp.tests;

import bigtp.core.AttributeCost;
import bigtp.core.TpAccess;
import bigtp.core.TpStore;

/**
 * Prova que o custo mostrado na GUI é o mesmo que o {@code handleUpgrade} desconta.
 *
 * <p>Os dois lados foram conferidos no bytecode do JAR gerado:
 *
 * <pre>
 * GUI / tela    -&gt; TpAccess.attrCstLong(int[],int)          (3 sítios em JRMCoreGuiScreen, 1 em StatSheetGui)
 * handleUpgrade -&gt; TpAccess.attrCstLong (guarda, offset 314)
 *               -&gt; TpAccess.spendAttrUpgrade (débito, offset 407)
 *                  cujo corpo começa com AttributeCost.total(int[],int)
 * </pre>
 *
 * <p>Este teste chama exatamente essas duas entradas ({@link TpAccess#attrCstLong} e
 * {@link AttributeCost#total}) com o mesmo array e o mesmo modo que o clique envia
 * ({@code b = atributo + modo*6}; o servidor faz {@code modo = b/6}), aplica o valor num
 * {@link TpStore} real e compara com o saldo. A configuração é injetada por
 * {@link AttributeCost#setConfig} porque o valor por ponto do JRMCore não existe fora do jogo; a
 * implementação executada é a mesma que vai no JAR.
 */
final class GuiChargeParityTest {

    /** Configuração do servidor de homologação (jinryuujrmcore.cfg). */
    private static final Config SHIPPED = new Config(0.75f, 0.5, 140, 16);

    /** Mesma config com "Attribute Cost multiplier" no máximo documentado (1000.0). */
    private static final Config COSTLY = new Config(0.75f, 1000.0, 140, 16);

    private static final int[][] ATTRIBUTE_SETS = {
        {2, 0, 0, 0, 0, 0},
        {10, 10, 10, 10, 10, 10},
        {5000, 5000, 5000, 0, 0, 0},
        {30000, 30000, 30000, 30000, 30000, 30000},
    };

    private GuiChargeParityTest() {
    }

    /** Todo modo (1/10/100/1000 pontos): mostrado == descontado, com saldo real. */
    static void displayedCostEqualsTheDeduction() {
        for (int[] attrs : ATTRIBUTE_SETS) {
            for (int mode = 0; mode <= 3; mode++) {
                assertParity(attrs, mode, SHIPPED, 5_000_000_000L);
            }
        }
    }

    /**
     * ×1000 acima de 2.147.483.647: o valor exibido e o descontado precisam ser o mesmo long, e o
     * espelho int precisa saturar (é o número que a build antiga mostrava).
     */
    static void x1000AboveIntMaxIsChargedExactly() {
        int[] attrs = {30000, 30000, 30000, 30000, 30000, 30000};
        long balance = 500_000_000_000L;
        AttributeCost.Config previous = AttributeCost.config();
        try {
            AttributeCost.setConfig(COSTLY);
            long shown = TpAccess.attrCstLong(attrs, 3);
            if (shown <= Integer.MAX_VALUE) {
                throw new AssertionError("fixture must exceed the int ceiling, got " + shown);
            }
            // base = 6 * 30000 * 0.75 = 135000; 1000 pontos de 135000*1000 + i*1000.
            long expected = 135_499_500_000L;
            if (shown != expected) {
                throw new AssertionError("x1000 cost " + shown + ", expected " + expected);
            }
            assertParity(attrs, 3, COSTLY, balance);
            if (TpStore.mirror(shown) != Integer.MAX_VALUE) {
                throw new AssertionError("int mirror must saturate, got " + TpStore.mirror(shown));
            }
        } finally {
            AttributeCost.setConfig(previous);
        }
    }

    /** Modo inválido não altera a paridade: os dois lados usam o multiplicador padrão (1). */
    static void unknownModeKeepsParity() {
        assertParity(new int[] {100, 0, 0, 0, 0, 0}, 9, SHIPPED, 1_000_000L);
    }

    private static void assertParity(int[] attrs, int mode, AttributeCost.Config config, long balance) {
        AttributeCost.Config previous = AttributeCost.config();
        try {
            AttributeCost.setConfig(config);
            long shown = TpAccess.attrCstLong(attrs, mode);
            long charged = AttributeCost.total(attrs, mode);
            if (shown != charged) {
                throw new AssertionError("attrs=" + java.util.Arrays.toString(attrs) + " mode=" + mode
                        + ": GUI mostra " + shown + ", handleUpgrade desconta " + charged);
            }
            if (shown <= 0L) {
                throw new AssertionError("fixture must be affordable, got " + shown);
            }
            FakeTag tag = new FakeTag();
            TpStore.write(tag, balance);
            long after = TpStore.spend(tag, charged);
            if (after != balance - shown) {
                throw new AssertionError("saldo " + balance + " - " + shown + " = " + (balance - shown)
                        + ", TpStore devolveu " + after);
            }
            if (TpStore.read(tag) != balance - shown) {
                throw new AssertionError("leitura do saldo diverge: " + TpStore.read(tag));
            }
        } finally {
            AttributeCost.setConfig(previous);
        }
    }

    /** Configuração mínima equivalente à do JRMCore para o cálculo de custo. */
    private static final class Config implements AttributeCost.Config {
        private final float[] attributeMulti = new float[6];
        private final double atcm;
        private final int startMinus;
        private final int min;

        Config(float multi, double atcm, int startMinus, int min) {
            for (int i = 0; i < 6; i++) {
                attributeMulti[i] = multi;
            }
            this.atcm = atcm;
            this.startMinus = startMinus;
            this.min = min;
        }

        @Override
        public int maxTP() {
            return 2_000_000_000;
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
            if (value >= 180000) { // checkLimit() * 6 com "Attribute Maximum" = 30000
                return 0;
            }
            int scaled = (int) (value * atcm);
            int minus = startMinus - value;
            if (minus < 0) {
                minus = 0;
            }
            int cost = scaled - minus;
            if (cost < min) {
                cost = min;
            } else if (cost > maxTP()) {
                cost = maxTP();
            }
            return cost;
        }

        @Override
        public int aboveLimit(int[] attrs) {
            float sum = 0f;
            for (int i = 0; i < 6; i++) {
                if (attributeMulti[i] > 0f) {
                    sum += attrs[i] * attributeMulti[i];
                    if (sum >= maxTP() || sum <= 0f) {
                        return maxTP();
                    }
                }
            }
            return (int) sum;
        }
    }
}
