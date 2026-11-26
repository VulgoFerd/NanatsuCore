package bigtp.patcher;

import bigtp.tests.Assert;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Fixture tests for {@link TpPatcher#isAdditiveTotalOf}.
 *
 * <p>The guard exists to prove that local 21 is the amount parsed from the packet and that local
 * 22 is {@code balance + 21}. Every case below builds the same method skeleton and breaks exactly
 * one of those facts, so a passing suite means the guard still distinguishes a gain from a total.
 */
public final class DeltaGuardTest implements Opcodes {

    private static final String JRMCORE = "JinRyuu/JRMCore/JRMCoreH";
    private static final String NBT = "net/minecraft/nbt/NBTTagCompound";
    private static final int BASE = 20;
    private static final int DELTA = 21;
    private static final int TOTAL = 22;

    private DeltaGuardTest() {
    }

    /** The shape the real method has: parse, add to the stored balance, cap, then write. */
    public static void acceptsCorrectShape() {
        MethodNode mn = fixture()
                .stashBalance(BASE)
                .stashDeltaFromParse(DELTA)
                .sum(BASE, DELTA, TOTAL)
                .cap(TOTAL)
                .write()
                .build();
        Assert.isTrue("correct shape accepted",
                TpPatcher.isAdditiveTotalOf(mn, TOTAL, DELTA, writeOf(mn)));
    }

    /** Local 21 must come from {@code Integer.parseInt}, not from a constant or another local. */
    public static void rejectsDeltaNotFromParse() {
        MethodNode mn = fixture()
                .stashBalance(BASE)
                .stashDeltaFromLiteral(DELTA)
                .sum(BASE, DELTA, TOTAL)
                .cap(TOTAL)
                .write()
                .build();
        Assert.isFalse("delta without parseInt rejected",
                TpPatcher.isAdditiveTotalOf(mn, TOTAL, DELTA, writeOf(mn)));
    }

    /** If the total slot is reused before the write, the written value is no longer a total. */
    public static void rejectsSlotReuseBeforeWrite() {
        MethodNode mn = fixture()
                .stashBalance(BASE)
                .stashDeltaFromParse(DELTA)
                .sum(BASE, DELTA, TOTAL)
                .cap(TOTAL)
                .reuseSlot(TOTAL)
                .write()
                .build();
        Assert.isFalse("reused total slot rejected",
                TpPatcher.isAdditiveTotalOf(mn, TOTAL, DELTA, writeOf(mn)));
    }

    /** The other operand of the sum must be the balance read from the compound. */
    public static void rejectsBaseNotFromTag() {
        MethodNode mn = fixture()
                .stashBalanceFromLiteral(BASE)
                .stashDeltaFromParse(DELTA)
                .sum(BASE, DELTA, TOTAL)
                .cap(TOTAL)
                .write()
                .build();
        Assert.isFalse("base not read from the tag rejected",
                TpPatcher.isAdditiveTotalOf(mn, TOTAL, DELTA, writeOf(mn)));
    }

    /** {@code delta + delta} is not a total, even though it involves the delta local. */
    public static void rejectsDeltaAddedToItself() {
        MethodNode mn = fixture()
                .stashBalance(BASE)
                .stashDeltaFromParse(DELTA)
                .sumOfItself(DELTA, TOTAL)
                .cap(TOTAL)
                .write()
                .build();
        Assert.isFalse("delta + delta rejected",
                TpPatcher.isAdditiveTotalOf(mn, TOTAL, DELTA, writeOf(mn)));
    }

    /** The delta has to be parsed before it is added, not after. */
    public static void rejectsDeltaStoredAfterTotal() {
        MethodNode mn = fixture()
                .stashBalance(BASE)
                .sum(BASE, DELTA, TOTAL)
                .stashDeltaFromParse(DELTA)
                .cap(TOTAL)
                .write()
                .build();
        Assert.isFalse("late delta rejected",
                TpPatcher.isAdditiveTotalOf(mn, TOTAL, DELTA, writeOf(mn)));
    }

    // ------------------------------------------------------------------ fixture

    private static Fixture fixture() {
        return new Fixture();
    }

    private static AbstractInsnNode writeOf(MethodNode mn) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && "gainCompat".equals(((MethodInsnNode) n).name)) {
                return n;
            }
        }
        throw new AssertionError("fixture is missing the write marker");
    }

    /** Builds the method skeleton one fact at a time, so each test breaks exactly one. */
    private static final class Fixture {

        private final MethodNode mn = new MethodNode(ACC_PUBLIC, "handleData",
                "(ILjava/lang/String;Lnet/minecraft/entity/player/EntityPlayer;)V", null, null);
        private final InsnList b = mn.instructions;

        /** {@code getInteger("jrmcTpint") -> ISTORE var}. */
        Fixture stashBalance(int var) {
            b.add(new VarInsnNode(ALOAD, 6));
            b.add(new LdcInsnNode("jrmcTpint"));
            b.add(new MethodInsnNode(INVOKEVIRTUAL, NBT, "func_74762_e",
                    "(Ljava/lang/String;)I", false));
            b.add(new VarInsnNode(ISTORE, var));
            return this;
        }

        /** A balance that does not come from the compound at all. */
        Fixture stashBalanceFromLiteral(int var) {
            b.add(new InsnNode(ICONST_0));
            b.add(new VarInsnNode(ISTORE, var));
            return this;
        }

        /** {@code Integer.parseInt("5") -> ISTORE var}. */
        Fixture stashDeltaFromParse(int var) {
            b.add(new LdcInsnNode("5"));
            b.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Integer", "parseInt",
                    "(Ljava/lang/String;)I", false));
            b.add(new VarInsnNode(ISTORE, var));
            return this;
        }

        /** A delta that is a constant, never parsed from the packet. */
        Fixture stashDeltaFromLiteral(int var) {
            b.add(new InsnNode(ICONST_5));
            b.add(new VarInsnNode(ISTORE, var));
            return this;
        }

        /** {@code ILOAD base; ILOAD delta; IADD; ISTORE total}. */
        Fixture sum(int base, int delta, int total) {
            b.add(new VarInsnNode(ILOAD, base));
            b.add(new VarInsnNode(ILOAD, delta));
            b.add(new InsnNode(IADD));
            b.add(new VarInsnNode(ISTORE, total));
            return this;
        }

        /** {@code ILOAD delta; ILOAD delta; IADD; ISTORE total}. */
        Fixture sumOfItself(int delta, int total) {
            b.add(new VarInsnNode(ILOAD, delta));
            b.add(new VarInsnNode(ILOAD, delta));
            b.add(new InsnNode(IADD));
            b.add(new VarInsnNode(ISTORE, total));
            return this;
        }

        /** The cap the original applies in place: {@code getMaxTP() -> ISTORE total}. */
        Fixture cap(int total) {
            b.add(new MethodInsnNode(INVOKESTATIC, JRMCORE, "getMaxTP", "()I", false));
            b.add(new VarInsnNode(ISTORE, total));
            return this;
        }

        /** Redefines the total slot with an unrelated value before the write. */
        Fixture reuseSlot(int total) {
            b.add(new InsnNode(ICONST_1));
            b.add(new VarInsnNode(ISTORE, total));
            return this;
        }

        /** The TP write the message rewrite hangs off. */
        Fixture write() {
            b.add(new VarInsnNode(ALOAD, 6));
            b.add(new LdcInsnNode("jrmcTpint"));
            b.add(new VarInsnNode(ILOAD, TOTAL));
            b.add(new MethodInsnNode(INVOKESTATIC, TpPatcher.ACCESS, "gainCompat",
                    "(L" + NBT + ";Ljava/lang/String;I)V", false));
            b.add(new InsnNode(RETURN));
            return this;
        }

        MethodNode build() {
            return mn;
        }
    }
}
