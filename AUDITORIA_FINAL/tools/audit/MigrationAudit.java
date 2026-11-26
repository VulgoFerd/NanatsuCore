package audit;

import bigtp.core.TpStore;
import bigtp.tests.FakeTag;

/**
 * Prova executavel do comportamento de migracao de saves existentes.
 * Cobre: save da implementacao anterior (bignum), save 1.1.x, save vanilla
 * (jrmcTpint), save ancestral (jrmcTp short) e personagem novo.
 */
public final class MigrationAudit {

    public static void main(String[] args) {
        FakeTag bignum = new FakeTag();
        bignum.withLong("jrmcTplong", 9000000000000000000L);
        bignum.withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        long bignumRead = TpStore.read(bignum);
        System.out.println("[bignum] jrmcTplong=9.000.000.000.000.000.000 jrmcTpint=2147483647"
                + " -> read=" + bignumRead + " loss=" + (9000000000000000000L - bignumRead));

        FakeTag v112 = new FakeTag();
        v112.withLong(TpStore.KEY_AUTHORITY, 1234567890123L);
        v112.withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        System.out.println("[1.1.x] jrmcTpL=1234567890123 -> read=" + TpStore.read(v112));

        FakeTag vanilla = new FakeTag();
        vanilla.withInt(TpStore.KEY_MIRROR, 1500000);
        System.out.println("[vanilla] jrmcTpint=1500000 -> read=" + TpStore.read(vanilla)
                + " authority=" + vanilla.getLong(TpStore.KEY_AUTHORITY));

        FakeTag atMax = new FakeTag();
        atMax.withInt(TpStore.KEY_MIRROR, Integer.MAX_VALUE);
        System.out.println("[vanilla em INT_MAX] jrmcTpint=2147483647 -> read=" + TpStore.read(atMax));

        FakeTag ancient = new FakeTag();
        ancient.withShort(TpStore.KEY_ANCIENT, (short) 32000);
        System.out.println("[ancestral] jrmcTp=32000 (short) -> read=" + TpStore.read(ancient));

        System.out.println("[novo] tag vazia -> read=" + TpStore.read(new FakeTag()));

        FakeTag inconsistent = new FakeTag();
        inconsistent.withInt(TpStore.KEY_MIRROR, -5);
        System.out.println("[inconsistente] jrmcTpint=-5 -> read=" + TpStore.read(inconsistent));
    }
}
