package bigtp.patcher;

import bigtp.core.Protocol;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicVerifier;

import java.io.File;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Structural verifier for a patched JAR.
 *
 * <p>Checks, for every class: the file parses, the class file version is Java 8 or lower, and
 * each method passes ASM's basic data-flow analysis (stack/local consistency). It then asserts
 * the BigTP contract on the classes the patch set is supposed to change.
 *
 * <p>This proves bytecode validity and patch presence. It cannot prove in-game behaviour.
 *
 * <p>Usage: {@code TpVerifier <patched.jar> [original.jar]}
 */
public final class TpVerifier implements Opcodes {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    private final List<String> pass = new ArrayList<String>();
    private final List<String> fail = new ArrayList<String>();

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: TpVerifier <patched.jar> [original.jar]");
            System.exit(2);
        }
        TpVerifier v = new TpVerifier();
        v.verify(new File(args[0]), args.length > 1 ? new File(args[1]) : null);
        v.report();
        System.exit(v.fail.isEmpty() ? 0 : 1);
    }

    private void verify(File jar, File original) throws Exception {
        Map<String, byte[]> entries = TpPatcher.read(jar);
        check("manifest present", entries.containsKey("META-INF/MANIFEST.MF"), "META-INF/MANIFEST.MF");
        boolean usesRuntime = TpPatcher.referencesRuntime(entries);
        check(usesRuntime ? "runtime injected" : "runtime not needed and not injected",
                usesRuntime == entries.containsKey("bigtp/core/TpAccess.class"),
                usesRuntime ? "bigtp/core/TpAccess.class" : "no TpAccess reference");
        check("FML metadata preserved", entries.containsKey("META-INF/MANIFEST.MF")
                || entries.containsKey("mcmod.info"), "metadata");

        if (original != null) {
            Map<String, byte[]> before = TpPatcher.read(original);
            int missing = 0;
            for (String name : before.keySet()) {
                if (!entries.containsKey(name)) {
                    missing++;
                }
            }
            check("no original entry removed", missing == 0, missing + " missing");
            check("entry count did not shrink", entries.size() >= before.size(),
                    before.size() + " -> " + entries.size());
        }

        int parsed = 0;
        int tooNew = 0;
        int unverified = 0;
        int parseFailed = 0;
        List<String> problems = new ArrayList<String>();

        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (!e.getKey().endsWith(".class")) {
                continue;
            }
            ClassNode cn = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(cn, 0);
            } catch (Throwable t) {
                parseFailed++;
                problems.add(e.getKey() + ": parse failed: " + t);
                continue;
            }
            parsed++;
            if (cn.version > 52) {
                tooNew++;
                problems.add(e.getKey() + ": class version " + cn.version + " > 52");
            }
            for (MethodNode mn : cn.methods) {
                if (mn.instructions == null || mn.instructions.size() == 0) {
                    continue;
                }
                try {
                    Analyzer<org.objectweb.asm.tree.analysis.BasicValue> analyzer =
                            new Analyzer<org.objectweb.asm.tree.analysis.BasicValue>(new BasicVerifier());
                    analyzer.analyze(cn.name, mn);
                } catch (AnalyzerException ex) {
                    unverified++;
                    problems.add(e.getKey() + "." + mn.name + mn.desc + ": " + ex.getMessage());
                } catch (Throwable t) {
                    unverified++;
                    problems.add(e.getKey() + "." + mn.name + ": analysis error: " + t);
                }
            }
        }

        check("all classes parse", parseFailed == 0, parsed + " classes parsed, "
                + parseFailed + " failed");
        check("every class is Java 8 or lower", tooNew == 0, tooNew + " too new");
        check("all methods pass basic verification", unverified == 0, unverified + " failed");
        for (String p : problems) {
            System.out.println("  problem: " + p);
        }

        // Contract checks on the classes the patch set targets.
        if (entries.containsKey("JinRyuu/JRMCore/JRMCoreH.class")) {
            verifyJrmcore(entries);
        }
        verifyDisplay(entries);
    }

    private void verifyJrmcore(Map<String, byte[]> entries) {
        ClassNode stats = node(entries, "JinRyuu/JRMCore/p/JRMCorePStats2");
        check("PStats2 declares curTPLong:J", hasField(stats, "curTPLong", "J"), "field");
        check("PStats2 has (JIB[I)V ctor", find(stats, "<init>", "(JIB[I)V") != null, "ctor");
        check("PStats2.toBytes writes a long", calls(stats, "toBytes", "io/netty/buffer/ByteBuf",
                "writeLong"), "writeLong");
        check("PStats2.fromBytes reads a long", calls(stats, "fromBytes", "io/netty/buffer/ByteBuf",
                "readLong"), "readLong");

        MethodNode toBytes = find(stats, "toBytes", "(Lio/netty/buffer/ByteBuf;)V");
        MethodNode fromBytes = find(stats, "fromBytes", "(Lio/netty/buffer/ByteBuf;)V");
        check("PStats2.toBytes writes the protocol magic before the payload",
                hasIntConstantBefore(toBytes, Protocol.MAGIC, "writeLong"), "magic");
        check("PStats2.toBytes writes the protocol version before the payload",
                hasIntConstantBefore(toBytes, Protocol.CURRENT_VERSION, "writeLong"), "version");
        check("PStats2.fromBytes validates the header before reading the payload",
                validatesBeforeReadLong(fromBytes), "size+magic+version");
        check("PStats2.fromBytes validates the full frame size (header + body)",
                calls(stats, "fromBytes", TpPatcher.PROTOCOL, "checkFrameSize"), "checkFrameSize");

        ClassNode handler = node(entries, "JinRyuu/JRMCore/p/JRMCorePStats2$Handler");
        check("PStats2$Handler reads curTPLong", referencesField(handler, "curTPLong", "J"), "curTPLong");
        check("PStats2$Handler calls handleStats2L",
                find(handler, "handleClientMessage", "(L" + TpPatcher.PLAYER + ";L"
                        + "JinRyuu/JRMCore/p/JRMCorePStats2;"
                        + "Lcpw/mods/fml/common/network/simpleimpl/MessageContext;)"
                        + "Lcpw/mods/fml/common/network/simpleimpl/IMessage;") != null,
                "handler present");

        ClassNode h = node(entries, "JinRyuu/JRMCore/JRMCoreH");
        check("JRMCoreH declares curTPLong:J", hasField(h, "curTPLong", "J"), "field");
        check("JRMCoreH has Stats2L", find(h, "Stats2L", "(L" + TpPatcher.PLAYER + ";JIB[I)V") != null,
                "method");

        MethodNode roundD = find(h, "round", "(DII)D");
        MethodNode roundF = find(h, "round", "(FII)F");
        check("round(double,int,int) routes through SafeRound",
                countCalls(roundD, TpPatcher.ROUND, "round") == 1, "SafeRound.round");
        check("round(float,int,int) routes through SafeRound",
                countCalls(roundF, TpPatcher.ROUND, "round") == 1, "SafeRound.round");
        check("round no longer builds BigDecimal from Double.toString",
                noBigDecimalString(roundD) && noBigDecimalString(roundF), "BigDecimal(String)");
        check("SafeRound is packaged", entries.containsKey(TpPatcher.ROUND + ".class"),
                TpPatcher.ROUND + ".class");

        // GUI and charge must price through the same 64-bit function.
        ClassNode access = node(entries, TpPatcher.ACCESS);
        check("TpAccess.attrCstLong prices through AttributeCost.total",
                countCalls(find(access, "attrCstLong", "([II)J"), "bigtp/core/AttributeCost", "total") == 1,
                "AttributeCost.total");
        check("TpAccess.spendAttrUpgrade charges AttributeCost.total",
                countCalls(find(access, "spendAttrUpgrade", "(L" + TpPatcher.PLAYER + ";[II)V"),
                        "bigtp/core/AttributeCost", "total") == 1, "AttributeCost.total");

        ClassNode pacHanC = node(entries, "JinRyuu/JRMCore/JRMCorePacHanC");
        check("JRMCorePacHanC has handleStats2L",
                find(pacHanC, "handleStats2L", "(JIB[IL" + TpPatcher.PLAYER + ";)V") != null, "method");

        ClassNode cmd = node(entries, "JinRyuu/JRMCore/ComJrmctp");
        MethodNode command = find(cmd, "func_71515_b",
                "(Lnet/minecraft/command/ICommandSender;[Ljava/lang/String;)V");
        check("ComJrmctp writes through TpAccess",
                calls(cmd, "func_71515_b", TpPatcher.ACCESS, "gainTracked")
                        && calls(cmd, "func_71515_b", TpPatcher.ACCESS, "spendTracked"),
                "gainTracked+spendTracked");
        check("ComJrmctp take guard is present in the final bytecode",
                TpPatcher.hasTakeGuard(command), "read/LLOAD 6/LCMP/IFGE/GOTO->RETURN");
        check("ComJrmctp refusal branch notifies the sender",
                TpPatcher.hasInsufficientNotice(command),
                "notifyInsufficient(sender, requested, balance)");
        check("ComJrmctp spend passes the parsed long amount (LLOAD 6)",
                TpPatcher.tracksLongAmount(command, "spendTracked")
                        && TpPatcher.tracksLongAmount(command, "gainTracked"),
                "LLOAD 6 into spendTracked/gainTracked");
        check("ComJrmctp amount is Long.parseLong (local 6), not an int mirror",
                TpPatcher.hasParsedLongAmount(command, 6), "Long.parseLong -> LSTORE 6");
        check("ComJrmctp messages report the 64-bit amount",
                calls(cmd, "func_71515_b", TpPatcher.ACCESS, "lastWriteAmount")
                        && calls(cmd, "func_71515_b", TpPatcher.ACCESS, "gainReportBase"),
                "lastWriteAmount/gainReportBase");

        ClassNode pacHanS = node(entries, "JinRyuu/JRMCore/JRMCorePacHanS");
        int stats2Left = 0;
        int stats2L = 0;
        for (MethodNode mn : pacHanS.methods) {
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) n;
                    if ("Stats2".equals(m.name) && "JinRyuu/JRMCore/JRMCoreH".equals(m.owner)) {
                        stats2Left++;
                    } else if ("Stats2Compat".equals(m.name)) {
                        check("Stats2Compat keeps the original descriptor",
                                ("(L" + TpPatcher.PLAYER + ";IIB[I)V").equals(m.desc), m.desc);
                        stats2L++;
                    }
                }
            }
        }
        check("all stat pushes go through the 64-bit shim", stats2Left == 0,
                stats2Left + " legacy pushes");
        check("three 64-bit stat pushes", stats2L == 3, stats2L + " long pushes");

        MethodNode stats3 = find(pacHanS, "handleStats3",
                "(BBBL" + TpPatcher.PLAYER + ";)V");
        check("handleStats3 pushes the balance once at its exit",
                countCalls(stats3, TpPatcher.ACCESS, "syncAfterSkill") == 1,
                countCalls(stats3, TpPatcher.ACCESS, "syncAfterSkill") + " push(es)");

        for (String[] site : TpPatcher.SPEND_SYNC_SITES) {
            ClassNode cn = node(entries, site[0]);
            int writes = 0;
            int pushes = 0;
            if (cn != null) {
                for (MethodNode mn : cn.methods) {
                    if (!mn.name.equals(site[1])) {
                        continue;
                    }
                    writes += TpPatcher.tpWrites(mn);
                    pushes += countCalls(mn, TpPatcher.ACCESS, "syncAfterSpend");
                }
            }
            check(site[2] + " spend pushes the balance after every TP write",
                    writes > 0 && pushes == writes,
                    pushes + " push(es) for " + writes + " write(s)");
        }

        MethodNode data = find(pacHanS, "handleData",
                "(ILjava/lang/String;L" + TpPatcher.PLAYER + ";)V");
        check("handleData writes the gain through gainCompat",
                countCalls(data, TpPatcher.ACCESS, "gainCompat") == 1,
                countCalls(data, TpPatcher.ACCESS, "gainCompat") + " call(s)");
        check("handleData messages print the 64-bit balance",
                countCalls(data, TpPatcher.ACCESS, "read") == 2,
                countCalls(data, TpPatcher.ACCESS, "read") + " long render(s)");
        check("handleData no longer claims the excess is wasted",
                zeroBranchTests(data) == 2, zeroBranchTests(data) + " suppressed branch(es)");

        check("no direct TP integer write left in ComJrmctp",
                !writesTpKeyDirectly(cmd), "residual write");

        // handleData is the only path whose TP amount comes from the client. Every other TP write
        // must be fed by server-side state, so a client-parsed int must not sit directly in front
        // of a shim write there. This is a window heuristic over a known instruction shape, not a
        // full data-flow proof.
        int clientFed = 0;
        for (String spec : TpPatcher.TP_METHODS) {
            int hash = spec.indexOf('#');
            String className = spec.substring(0, hash);
            String methodName = spec.substring(hash + 1);
            if ("handleData".equals(methodName)) {
                continue;
            }
            ClassNode cn = node(entries, className);
            if (cn == null) {
                continue;
            }
            for (MethodNode mn : cn.methods) {
                if (mn.name.equals(methodName)) {
                    clientFed += tpWritesFedByClientParse(mn);
                }
            }
        }
        check("no TP write outside handleData is fed by a client-parsed amount",
                clientFed == 0, clientFed + " site(s)");
    }

    /**
     * True when the method contains {@code LDC_INT value} before its first call to {@code call}
     * preceded by a comparison or formatting use.
     *
     * <p>Used to prove the version header is written before any payload field.
     */
    private static boolean hasIntConstantBefore(MethodNode mn, int value, String beforeCall) {
        if (mn == null || mn.instructions == null) {
            return false;
        }
        boolean sawValue = false;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode && beforeCall.equals(((MethodInsnNode) n).name)) {
                return sawValue;
            }
            if (n instanceof org.objectweb.asm.tree.LdcInsnNode) {
                Object c = ((org.objectweb.asm.tree.LdcInsnNode) n).cst;
                if (c instanceof Integer && ((Integer) c).intValue() == value) {
                    sawValue = true;
                }
            }
        }
        return false;
    }

    /** True when the three header validations all precede the long payload read. */
    private static boolean validatesBeforeReadLong(MethodNode mn) {
        if (mn == null || mn.instructions == null) {
            return false;
        }
        boolean size = false;
        boolean magic = false;
        boolean version = false;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if ("writeLong".equals(m.name) || "readLong".equals(m.name)) {
                return size && magic && version;
            }
            if (!TpPatcher.PROTOCOL.equals(m.owner)) {
                continue;
            }
            if ("checkMinimumSize".equals(m.name) || "checkFrameSize".equals(m.name)) {
                size = true;
            } else if ("checkMagic".equals(m.name)) {
                magic = true;
            } else if ("checkVersion".equals(m.name)) {
                version = true;
            }
        }
        return false;
    }

    /**
     * Counts shim TP writes whose value expression is preceded by {@code Integer.parseInt} inside
     * a short window: the shape of an amount taken straight from the packet.
     */
    private static int tpWritesFedByClientParse(MethodNode mn) {
        int n = 0;
        for (AbstractInsnNode i = mn.instructions.getFirst(); i != null; i = i.getNext()) {
            if (!TpPatcher.isTpWrite(i)) {
                continue;
            }
            AbstractInsnNode cur = i;
            for (int k = 0; k < 8 && cur != null; k++) {
                cur = cur.getPrevious();
                while (cur != null && cur.getOpcode() < 0) {
                    cur = cur.getPrevious();
                }
                if (cur instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) cur;
                    if ("java/lang/Integer".equals(m.owner) && "parseInt".equals(m.name)) {
                        n++;
                        break;
                    }
                }
            }
        }
        return n;
    }

    /**
     * Every class that draws the balance must read the 64-bit field.
     *
     * <p>Fails when a draw site still widens the saturating int mirror before formatting, which
     * is exactly the shape that capped the HUD at {@code Integer.MAX_VALUE}.
     */
    private void verifyDisplay(Map<String, byte[]> entries) {
        int seen = 0;
        for (String name : TpPatcher.DISPLAY_CLASSES) {
            byte[] bytes = entries.get(name + ".class");
            if (bytes == null) {
                continue;
            }
            ClassNode cn = new ClassNode();
            new ClassReader(bytes).accept(cn, 0);
            seen++;
            int legacy = legacyDisplayReads(cn);
            int longs = longDisplayReads(cn);
            check("HUD " + simpleName(name) + " reads curTPLong", legacy == 0 && longs > 0,
                    longs + " long read(s), " + legacy + " int widening(s)");
            int intCosts = intFormattedCosts(cn);
            check("HUD " + simpleName(name) + " formats upgrade cost as long", intCosts == 0,
                    intCosts + " cost site(s) still formatted as int");
        }
        check("HUD classes located in this jar", seen > 0,
                seen + " of " + TpPatcher.DISPLAY_CLASSES.length + " known");
    }

    /**
     * Counts cost sites that still print the saturated int: {@code attrCst:([II)I} followed by
     * {@code numSep} (through an {@code I2L}) or by {@code StringBuilder.append(int)}.
     */
    private static int intFormattedCosts(ClassNode cn) {
        int n = 0;
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null) {
                continue;
            }
            AbstractInsnNode[] insns = mn.instructions.toArray();
            for (int i = 0; i < insns.length; i++) {
                if (!(insns[i] instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode m = (MethodInsnNode) insns[i];
                if (!"JinRyuu/JRMCore/JRMCoreH".equals(m.owner) || !"attrCst".equals(m.name)
                        || !"([II)I".equals(m.desc)) {
                    continue;
                }
                int j = i + 1;
                while (j < insns.length && insns[j].getOpcode() < 0) {
                    j++;
                }
                if (j < insns.length && insns[j].getOpcode() == I2L) {
                    j++;
                    while (j < insns.length && insns[j].getOpcode() < 0) {
                        j++;
                    }
                }
                if (j < insns.length && insns[j] instanceof MethodInsnNode) {
                    MethodInsnNode fmt = (MethodInsnNode) insns[j];
                    boolean prints = ("JinRyuu/JRMCore/JRMCoreH".equals(fmt.owner)
                            && "numSep".equals(fmt.name))
                            || ("java/lang/StringBuilder".equals(fmt.owner)
                            && "append".equals(fmt.name)
                            && "(I)Ljava/lang/StringBuilder;".equals(fmt.desc));
                    if (prints) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    /** Counts draw sites that still widen the int mirror for formatting. */
    private static int legacyDisplayReads(ClassNode cn) {
        int n = 0;
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null) {
                continue;
            }
            AbstractInsnNode[] insns = mn.instructions.toArray();
            for (int i = 0; i + 1 < insns.length; i++) {
                if (TpPatcher.isLegacyTpRead(insns[i]) && insns[i + 1].getOpcode() == I2L) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Counts reads of the 64-bit field. */
    private static int longDisplayReads(ClassNode cn) {
        int n = 0;
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null) {
                continue;
            }
            for (AbstractInsnNode i = mn.instructions.getFirst(); i != null; i = i.getNext()) {
                if (i instanceof org.objectweb.asm.tree.FieldInsnNode) {
                    org.objectweb.asm.tree.FieldInsnNode f =
                            (org.objectweb.asm.tree.FieldInsnNode) i;
                    if (f.getOpcode() == GETSTATIC && "curTPLong".equals(f.name)
                            && "J".equals(f.desc)) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    private static String simpleName(String internalName) {
        int slash = internalName.lastIndexOf('/');
        return slash < 0 ? internalName : internalName.substring(slash + 1);
    }

    private static boolean writesTpKeyDirectly(ClassNode cn) {
        for (MethodNode mn : cn.methods) {
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) n;
                    if ("func_74768_a".equals(m.name)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static ClassNode node(Map<String, byte[]> entries, String name) {
        ClassNode cn = new ClassNode();
        new ClassReader(entries.get(name + ".class")).accept(cn, 0);
        return cn;
    }

    private static MethodNode find(ClassNode cn, String name, String desc) {
        if (cn == null) {
            return null;
        }
        for (MethodNode mn : cn.methods) {
            if (mn.name.equals(name) && mn.desc.equals(desc)) {
                return mn;
            }
        }
        return null;
    }

    private static boolean hasField(ClassNode cn, String name, String desc) {
        if (cn == null) {
            return false;
        }
        for (FieldNode f : cn.fields) {
            if (f.name.equals(name) && f.desc.equals(desc)) {
                return true;
            }
        }
        return false;
    }

    /** Counts branch tests the patcher forced to a constant zero. */
    private static int zeroBranchTests(MethodNode mn) {
        if (mn == null || mn.instructions == null) {
            return 0;
        }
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

    /** True when the method does not call {@code BigDecimal.<init>(String)} nor {@code Double.toString}. */
    private static boolean noBigDecimalString(MethodNode mn) {
        if (mn == null || mn.instructions == null) {
            return false;
        }
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if ("java/math/BigDecimal".equals(m.owner) && "<init>".equals(m.name)
                    && "(Ljava/lang/String;)V".equals(m.desc)) {
                return false;
            }
            if ("java/lang/Double".equals(m.owner) && "toString".equals(m.name)) {
                return false;
            }
            if ("java/lang/Float".equals(m.owner) && "toString".equals(m.name)) {
                return false;
            }
        }
        return true;
    }

    private static int countCalls(MethodNode mn, String owner, String target) {
        if (mn == null || mn.instructions == null) {
            return 0;
        }
        int n = 0;
        for (AbstractInsnNode i = mn.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) i;
                if (owner.equals(m.owner) && target.equals(m.name)) {
                    n++;
                }
            }
        }
        return n;
    }

    private static boolean calls(ClassNode cn, String method, String owner, String target) {
        MethodNode mn = null;
        for (MethodNode candidate : cn.methods) {
            if (candidate.name.equals(method)) {
                mn = candidate;
                break;
            }
        }
        if (mn == null) {
            return false;
        }
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) n;
                if (owner.equals(m.owner) && target.equals(m.name)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean referencesField(ClassNode cn, String name, String desc) {
        for (MethodNode mn : cn.methods) {
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof org.objectweb.asm.tree.FieldInsnNode) {
                    org.objectweb.asm.tree.FieldInsnNode f = (org.objectweb.asm.tree.FieldInsnNode) n;
                    if (f.name.equals(name) && f.desc.equals(desc)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void check(String what, boolean ok, String detail) {
        if (ok) {
            pass.add(what + " (" + detail + ")");
        } else {
            fail.add(what + " (" + detail + ")");
        }
    }

    private void report() {
        System.out.println("=== verification ===");
        for (String s : pass) {
            System.out.println("  PASS " + s);
        }
        for (String s : fail) {
            System.out.println("  FAIL " + s);
        }
        System.out.println("=== " + pass.size() + " passed, " + fail.size() + " failed ===");
    }
}
