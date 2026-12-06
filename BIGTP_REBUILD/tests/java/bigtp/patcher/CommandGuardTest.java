package bigtp.patcher;

import bigtp.core.TpAccess;
import bigtp.tests.Assert;

import net.minecraft.nbt.NBTTagCompound;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.File;
import java.util.Map;

/**
 * Tests the {@code /jrmctp} write rewrite against the <em>real</em> JRMCore method, not a
 * hand-written lookalike.
 *
 * <p>The previous implementation skipped the balance guard when the take site was not found and
 * did not require a return to anchor the jump target. Either case produced a JAR that looked
 * patched but kept the old success path. These tests load
 * {@code JinRyuu/JRMCore/ComJrmctp.class} from the verified original JAR, apply
 * {@link TpPatcher#patchCommandWrites}, and assert both the positive result and each refusal.
 */
public final class CommandGuardTest implements Opcodes {

    private static final String JAR = "originals/JRMCore-v1.3.51-original.jar";
    private static final String CLASS = "JinRyuu/JRMCore/ComJrmctp";
    private static final String DESC =
            "(Lnet/minecraft/command/ICommandSender;[Ljava/lang/String;)V";

    private CommandGuardTest() {
    }

    /** The real method receives the guard and both tracked writes, using local 6. */
    public static void insertsGuardInTheRealBytecode() throws Exception {
        MethodNode mn = originalMethod();

        TpPatcher.patchCommandWrites(mn);

        Assert.isTrue("guard present after patch", TpPatcher.hasTakeGuard(mn));
        Assert.isTrue("refusal branch notifies the sender", TpPatcher.hasInsufficientNotice(mn));
        Assert.isTrue("spendTracked receives LLOAD 6", TpPatcher.tracksLongAmount(mn, "spendTracked"));
        Assert.isTrue("gainTracked receives LLOAD 6", TpPatcher.tracksLongAmount(mn, "gainTracked"));
        Assert.isTrue("amount still comes from Long.parseLong", TpPatcher.hasParsedLongAmount(mn, 6));
        Assert.isTrue("a RETURN still closes the method", TpPatcher.lastReturn(mn) != null);
    }

    /** Without the take write there is nothing to guard, so the patch must abort. */
    public static void refusesWhenTheTakeWriteIsMissing() throws Exception {
        MethodNode mn = originalMethod();
        removeTakeWrite(mn);

        Assert.isTrue("missing take write is refused", rejected(mn));
    }

    /** Without a RETURN the end label has no valid destination. */
    public static void refusesWhenThereIsNoReturn() throws Exception {
        MethodNode mn = originalMethod();
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; ) {
            AbstractInsnNode next = n.getNext();
            if (n.getOpcode() == RETURN) {
                mn.instructions.remove(n);
            }
            n = next;
        }

        Assert.isTrue("missing RETURN is refused", rejected(mn));
    }

    /** The amount has to be the Long.parseLong result in local 6, not the int mirror. */
    public static void refusesWhenLocalSixIsNotTheParsedAmount() throws Exception {
        MethodNode mn = originalMethod();
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof VarInsnNode && n.getOpcode() == LSTORE
                    && ((VarInsnNode) n).var == 6) {
                ((VarInsnNode) n).var = 5;
                break;
            }
        }

        Assert.isTrue("unverified amount local is refused", rejected(mn));
    }

    /** The refusal message names both values and reaches the command sender. */
    public static void refusalMessageIsClearAndSent() {
        String message = TpAccess.insufficientMessage(9_000_000_000L, 1_000L);
        Assert.isTrue("message mentions the requested amount",
                message.contains("9000000000"));
        Assert.isTrue("message mentions the current balance", message.contains("1000"));
        Assert.isTrue("message says the spend was cancelled", message.contains("cancelado"));

        final String[] delivered = new String[1];
        net.minecraft.command.ICommandSender sender = new net.minecraft.command.ICommandSender() {
            @Override
            public void func_145747_a(net.minecraft.util.IChatComponent text) {
                delivered[0] = ((net.minecraft.util.ChatComponentText) text).func_150260_c();
            }
        };
        TpAccess.notifyInsufficient(sender, 9_000_000_000L, 1_000L);
        Assert.equal("sender receives the refusal", message, delivered[0]);
    }

    /**
     * The guard and the tracked write agree on what "insufficient" means: an amount above the
     * balance is refused without touching authority or mirror, and an affordable amount is
     * deducted exactly.
     */
    public static void trackedSpendMatchesTheGuardSemantics() {
        NBTTagCompound nbt = new NBTTagCompound();
        TpAccess.set(nbt, 100L);
        int mirrorBefore = TpAccess.readInt(nbt);

        TpAccess.spendTracked(nbt, 500L);
        Assert.equal("refused spend leaves authority untouched", 100L, TpAccess.read(nbt));
        Assert.equal("refused spend leaves mirror untouched", mirrorBefore, TpAccess.readInt(nbt));
        Assert.equal("refused spend reports zero applied", 0L, TpAccess.lastWriteAmount());

        TpAccess.spendTracked(nbt, 40L);
        Assert.equal("affordable spend is applied", 60L, TpAccess.read(nbt));
        Assert.equal("applied amount is reported", 40L, TpAccess.lastWriteAmount());
    }

    // ------------------------------------------------------------------ fixture

    private static MethodNode originalMethod() throws Exception {
        Map<String, byte[]> entries = TpPatcher.read(new File(JAR));
        byte[] bytes = entries.get(CLASS + ".class");
        if (bytes == null) {
            throw new AssertionError(CLASS + ".class not found in " + JAR);
        }
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, 0);
        for (MethodNode mn : cn.methods) {
            if (mn.name.equals("func_71515_b") && mn.desc.equals(DESC)) {
                return mn;
            }
        }
        throw new AssertionError("func_71515_b not found in " + CLASS);
    }

    /** Breaks the take write only: the add write shares the call name but uses ILOAD 16. */
    private static void removeTakeWrite(MethodNode mn) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if (!"func_74768_a".equals(m.name)) {
                continue;
            }
            AbstractInsnNode prev = m.getPrevious();
            while (prev != null && prev.getOpcode() < 0) {
                prev = prev.getPrevious();
            }
            if (prev instanceof VarInsnNode && prev.getOpcode() == ILOAD
                    && ((VarInsnNode) prev).var == 14) {
                m.name = "notTheTpWrite";
                return;
            }
        }
        throw new AssertionError("take write not found in the original method");
    }

    private static boolean rejected(MethodNode mn) {
        try {
            TpPatcher.patchCommandWrites(mn);
        } catch (IllegalStateException expected) {
            return true;
        }
        return false;
    }
}
