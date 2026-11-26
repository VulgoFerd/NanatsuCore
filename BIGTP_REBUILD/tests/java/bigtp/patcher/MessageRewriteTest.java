package bigtp.patcher;

import bigtp.tests.Assert;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Fixture tests for the "and now has" rewrite in {@code JRMCorePacHanS.handleData}.
 *
 * <p>The fixture reproduces the real instruction shape without needing Minecraft: a builder
 * appends a literal, then the TP total from local 22, then the confirmation text. The rewrite
 * must replace the {@code ILOAD 22} + {@code append(I)} pair with a call that reads the 64-bit
 * balance and {@code append(J)}, stop where local 22 is reused, and leave the delta (local 21)
 * and every other int append alone.
 */
public final class MessageRewriteTest implements Opcodes {

    private static final String BUILDER = "java/lang/StringBuilder";
    private static final String APPEND_I = "(I)Ljava/lang/StringBuilder;";
    private static final String APPEND_J = "(J)Ljava/lang/StringBuilder;";
    private static final String APPEND_STRING = "(Ljava/lang/String;)Ljava/lang/StringBuilder;";

    private MessageRewriteTest() {
    }

    /** Both confirmation sites (log and chat) must read the 64-bit balance. */
    public static void rewritesBothMessages() {
        MethodNode mn = handleData(2);
        AbstractInsnNode write = firstWrite(mn);
        AbstractInsnNode end = TpPatcher.nextStoreOf(mn, write, 22);

        int rewritten = TpPatcher.retargetTotalMessages(mn, write, end, 22, 6);
        Assert.equal("rewritten sites", 2, rewritten);
        Assert.equal("long balance reads", 2, countCalls(mn, TpPatcher.ACCESS, "read"));
        Assert.equal("long appends", 2, countAppend(mn, APPEND_J));
        // The delta and the post-boundary site stay on the int overload.
        Assert.equal("int appends outside the rewrite", 2, countAppend(mn, APPEND_I));
    }

    /** The delta (local 21) is still printed as an int; only the total changes type. */
    public static void leavesTheDeltaAsInt() {
        MethodNode mn = handleData(1);
        AbstractInsnNode write = firstWrite(mn);
        AbstractInsnNode end = TpPatcher.nextStoreOf(mn, write, 22);

        TpPatcher.retargetTotalMessages(mn, write, end, 22, 6);

        int deltaAppends = 0;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof VarInsnNode) || n.getOpcode() != ILOAD
                    || ((VarInsnNode) n).var != 21) {
                continue;
            }
            AbstractInsnNode next = nextReal(n);
            if (next instanceof MethodInsnNode && APPEND_I.equals(((MethodInsnNode) next).desc)) {
                deltaAppends++;
            }
        }
        Assert.equal("delta still appended as int", 1, deltaAppends);
    }

    /** Nothing after the slot is reused for another value may be rewritten. */
    public static void stopsWhereTheTotalSlotIsReused() {
        MethodNode mn = handleData(1);
        AbstractInsnNode write = firstWrite(mn);
        AbstractInsnNode end = TpPatcher.nextStoreOf(mn, write, 22);

        TpPatcher.retargetTotalMessages(mn, write, end, 22, 6);

        // The trailing site reads local 22 after the slot was redefined; it must stay int.
        AbstractInsnNode boundary = end;
        AbstractInsnNode afterStore = nextReal(boundary);
        AbstractInsnNode afterLoad = afterStore == null ? null : nextReal(afterStore);
        AbstractInsnNode append = afterLoad == null ? null : nextReal(afterLoad);
        Assert.isTrue("trailing append is still the int overload", append instanceof MethodInsnNode
                && APPEND_I.equals(((MethodInsnNode) append).desc));
        Assert.equal("only the pre-boundary site reads the balance", 1,
                countCalls(mn, TpPatcher.ACCESS, "read"));
    }

    /**
     * The "and N has gone wasted!" branch must be forced to the plain path: the 64-bit authority
     * keeps the excess, so reporting it as wasted is false.
     */
    public static void neutralisesTheWastedClaim() {
        MethodNode mn = new MethodNode(ACC_PUBLIC, "handleData", "()V", null, null);
        InsnList b = mn.instructions;
        b.add(new VarInsnNode(ILOAD, 22));
        b.add(new MethodInsnNode(INVOKESTATIC, "JinRyuu/JRMCore/JRMCoreH", "getMaxTP", "()I",
                false));
        b.add(new InsnNode(ISUB));
        b.add(new VarInsnNode(ISTORE, 23));
        b.add(new VarInsnNode(ALOAD, 6));
        b.add(new LdcInsnNode("jrmcTpint"));
        b.add(new VarInsnNode(ILOAD, 22));
        MethodInsnNode write = new MethodInsnNode(INVOKESTATIC, TpPatcher.ACCESS, "gainCompat",
                "(Lnet/minecraft/nbt/NBTTagCompound;Ljava/lang/String;I)V", false);
        b.add(write);
        b.add(new LdcInsnNode(" TP"));
        b.add(new InsnNode(POP));
        LabelNode plainPath = new LabelNode();
        b.add(new VarInsnNode(ILOAD, 23));
        b.add(new JumpInsnNode(IFLE, plainPath));
        b.add(new LdcInsnNode(" has gone wasted!"));
        b.add(new InsnNode(POP));
        b.add(plainPath);
        b.add(new InsnNode(RETURN));

        int sites = TpPatcher.neutraliseWastedClaim(mn, write, null, 22);

        Assert.equal("neutralised branches", 1, sites);
        Assert.equal("wasted local no longer read", 0, countLoads(mn, 23));
        Assert.equal("zero tests before a branch", 1, zeroBranchTests(mn));
    }

    /** A different site count is reported, so the caller can refuse a partial message fix. */
    public static void reportsTheSiteCount() {
        MethodNode mn = handleData(1);
        AbstractInsnNode write = firstWrite(mn);
        AbstractInsnNode end = TpPatcher.nextStoreOf(mn, write, 22);
        Assert.equal("single site reported", 1,
                TpPatcher.retargetTotalMessages(mn, write, end, 22, 6));
    }

    // ------------------------------------------------------------------ fixture

    /**
     * Builds a method shaped like the real one: N message sites reading local 22, a delta append
     * on local 21, then a store into local 22 that ends the block, then one more int append.
     */
    private static MethodNode handleData(int sites) {
        MethodNode mn = new MethodNode(ACC_PUBLIC, "handleData",
                "(ILjava/lang/String;Lnet/minecraft/entity/player/EntityPlayer;)V", null, null);
        InsnList b = mn.instructions;
        b.add(writeMarker());
        for (int i = 0; i < sites; i++) {
            b.add(builderPlaceholder());
            b.add(new LdcInsnNode(" TP and now has"));
            b.add(new MethodInsnNode(INVOKEVIRTUAL, BUILDER, "append", APPEND_STRING, false));
            b.add(new VarInsnNode(ILOAD, 22));
            b.add(new MethodInsnNode(INVOKEVIRTUAL, BUILDER, "append", APPEND_I, false));
            b.add(new InsnNode(POP));
        }
        b.add(builderPlaceholder());
        b.add(new LdcInsnNode("You have successfully bought"));
        b.add(new MethodInsnNode(INVOKEVIRTUAL, BUILDER, "append", APPEND_STRING, false));
        b.add(new VarInsnNode(ILOAD, 21));
        b.add(new MethodInsnNode(INVOKEVIRTUAL, BUILDER, "append", APPEND_I, false));
        b.add(new InsnNode(POP));

        // Boundary: local 22 stops being the total.
        b.add(new InsnNode(ICONST_1));
        b.add(new VarInsnNode(ISTORE, 22));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new VarInsnNode(ILOAD, 22));
        b.add(new MethodInsnNode(INVOKEVIRTUAL, BUILDER, "append", APPEND_I, false));
        b.add(new InsnNode(POP));
        b.add(new InsnNode(RETURN));
        return mn;
    }

    /** Stands in for the StringBuilder receiver; the stack is never executed in these tests. */
    private static InsnNode builderPlaceholder() {
        return new InsnNode(NOP);
    }

    private static MethodInsnNode writeMarker() {
        return new MethodInsnNode(INVOKESTATIC, TpPatcher.ACCESS, "gainCompat",
                "(Lnet/minecraft/nbt/NBTTagCompound;Ljava/lang/String;I)V", false);
    }

    private static AbstractInsnNode firstWrite(MethodNode mn) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode
                    && "gainCompat".equals(((MethodInsnNode) n).name)) {
                return n;
            }
        }
        throw new AssertionError("fixture is missing the write marker");
    }

    private static AbstractInsnNode nextReal(AbstractInsnNode from) {
        AbstractInsnNode n = from.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }

    private static int countCalls(MethodNode mn, String owner, String name) {
        int n = 0;
        for (AbstractInsnNode i = mn.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) i;
                if (owner.equals(m.owner) && name.equals(m.name)) {
                    n++;
                }
            }
        }
        return n;
    }

    private static int countLoads(MethodNode mn, int var) {
        int n = 0;
        for (AbstractInsnNode i = mn.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof VarInsnNode && i.getOpcode() == ILOAD && ((VarInsnNode) i).var == var) {
                n++;
            }
        }
        return n;
    }

    private static int zeroBranchTests(MethodNode mn) {
        int n = 0;
        for (AbstractInsnNode i = mn.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() != IFLE) {
                continue;
            }
            AbstractInsnNode prev = i.getPrevious();
            while (prev != null && prev.getOpcode() < 0) {
                prev = prev.getPrevious();
            }
            if (prev != null && prev.getOpcode() == ICONST_0) {
                n++;
            }
        }
        return n;
    }

    private static int countAppend(MethodNode mn, String desc) {
        int n = 0;
        for (AbstractInsnNode i = mn.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) i;
                if (BUILDER.equals(m.owner) && "append".equals(m.name) && desc.equals(m.desc)) {
                    n++;
                }
            }
        }
        return n;
    }
}
