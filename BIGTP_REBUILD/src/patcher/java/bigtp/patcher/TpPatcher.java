package bigtp.patcher;

import bigtp.core.Protocol;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * BigTP rebuild patcher.
 *
 * <p>Input is a verified original JRMCore JAR, output is a new JAR that carries the 64-bit TP
 * runtime. The patcher never writes to its input and refuses to run twice on the same JAR.
 *
 * <p>Usage: {@code TpPatcher <input.jar> <output.jar> <expected-sha256> <runtime-classes-dir>}
 */
public final class TpPatcher implements Opcodes {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    static final String TP = "jrmcTpint";
    static final String ACCESS = "bigtp/core/TpAccess";
    static final String PROTOCOL = "bigtp/core/Protocol";
    static final String ROUND = "bigtp/core/SafeRound";

    /** How far back from a store the {@code Integer.parseInt} call may sit. */
    private static final int PARSE_LOOKBACK = 6;
    static final String NBT = "net/minecraft/nbt/NBTTagCompound";
    static final String PLAYER = "net/minecraft/entity/player/EntityPlayer";

    private static final String SET_INT_NBT = "func_74768_a";
    private static final String GET_INT_NBT = "func_74762_e";

    /** Methods that read or write the TP key; only these are rewritten. */
    static final String[] TP_METHODS = {
        "JinRyuu/JRMCore/ComJrmc#func_71515_b",
        "JinRyuu/JRMCore/ComJrmcCheck#func_71515_b",
        "JinRyuu/JRMCore/ComJrmcRacialSkill#func_71515_b",
        "JinRyuu/JRMCore/ComJrmcRacialSkill#canAfford",
        "JinRyuu/JRMCore/ComJrmctp#func_71515_b",
        "JinRyuu/JRMCore/JRMCoreComTickH#updatePlayersData",
        "JinRyuu/JRMCore/JRMCoreH#expPls",
        "JinRyuu/JRMCore/JRMCoreH#jrmcExp",
        "JinRyuu/JRMCore/JRMCoreH#tpalgn",
        "JinRyuu/JRMCore/JRMCorePacHanS#handleData",
        "JinRyuu/JRMCore/JRMCorePacHanS#handleQuad",
        "JinRyuu/JRMCore/JRMCorePacHanS#handleTech",
        "JinRyuu/JRMCore/JRMCorePacHanS#handleStats3",
        "JinRyuu/JRMCore/JRMCorePacHanS#handleUpgrade",
        "JinRyuu/JRMCore/JRMCorePacHanS#handleChar",
        "JinRyuu/JRMCore/JRMCorePacHanS#handleTick"
    };

    /** Every class the patch set can touch, parsed once and written once. */
    private static final String[] PATCHED_CLASSES = {
        "JinRyuu/JRMCore/ComJrmc",
        "JinRyuu/JRMCore/ComJrmcCheck",
        "JinRyuu/JRMCore/ComJrmcRacialSkill",
        "JinRyuu/JRMCore/ComJrmctp",
        "JinRyuu/JRMCore/JRMCoreComTickH",
        "JinRyuu/JRMCore/JRMCoreH",
        "JinRyuu/JRMCore/JRMCorePacHanC",
        "JinRyuu/JRMCore/JRMCorePacHanS",
        "JinRyuu/JRMCore/p/JRMCorePStats2",
        "JinRyuu/JRMCore/p/JRMCorePStats2$Handler"
    };

    /** GUI classes in JRMCore that print the TP balance. */
    private static final String[] JRMCORE_DISPLAY = {
        "JinRyuu/JRMCore/JRMCoreGuiBars",
        "JinRyuu/JRMCore/JRMCoreGuiSCM",
        "JinRyuu/JRMCore/JRMCoreGuiScreen"
    };

    private static final String DBC_DISPLAY = "JinRyuu/DragonBC/common/Gui/DBCTalkGui";

    private static final String NPC_DISPLAY = "kamkeel/npcdbc/client/gui/dbc/StatSheetGui";

    /** Every class that draws the balance, across the three JARs. */
    static final String[] DISPLAY_CLASSES = {
        "JinRyuu/JRMCore/JRMCoreGuiBars",
        "JinRyuu/JRMCore/JRMCoreGuiSCM",
        "JinRyuu/JRMCore/JRMCoreGuiScreen",
        DBC_DISPLAY,
        NPC_DISPLAY
    };

    private final List<String> log = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private final Map<String, ClassNode> nodes = new LinkedHashMap<String, ClassNode>();
    private final Map<String, byte[]> originalBytes = new LinkedHashMap<String, byte[]>();
    private final java.util.Set<String> modified = new java.util.LinkedHashSet<String>();

    /** Optional diagnostic filter: {@code -Dbigtp.skip=reward,sync,legacy}. */
    private static final java.util.Set<String> SKIP = new java.util.HashSet<String>();

    static {
        String skip = System.getProperty("bigtp.skip", "");
        for (String part : skip.split(",")) {
            if (!part.trim().isEmpty()) {
                SKIP.add(part.trim());
            }
        }
    }

    private static boolean enabled(String step) {
        return !SKIP.contains(step);
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.err.println("usage: TpPatcher <input.jar> <output.jar> <expected-sha256> <runtime-classes-dir>");
            System.exit(2);
        }
        TpPatcher patcher = new TpPatcher();
        int status = patcher.run(args[0], args[1], args[2], args[3]);
        System.exit(status);
    }

    int run(String inPath, String outPath, String expectedSha, String runtimeDir) throws Exception {
        File in = new File(inPath);
        File out = new File(outPath);
        if (!in.isFile()) {
            fail("input JAR not found: " + inPath);
            return dump();
        }
        if (out.exists()) {
            fail("refusing to overwrite existing output: " + outPath);
            return dump();
        }

        String actual = sha256(in.toPath());
        if (!actual.equalsIgnoreCase(expectedSha)) {
            fail("baseline mismatch for " + inPath);
            fail("  expected " + expectedSha);
            fail("  actual   " + actual);
            return dump();
        }
        log.add("baseline verified: " + actual);

        Map<String, byte[]> entries = read(in);
        if (entries.containsKey("bigtp/core/TpAccess.class")) {
            fail("input already contains the BigTP runtime; refusing to patch twice");
            return dump();
        }

        Map<String, byte[]> runtime = readRuntime(new File(runtimeDir));
        int usable = 0;
        for (String name : runtime.keySet()) {
            if (name.startsWith("bigtp/") && name.endsWith(".class")) {
                usable++;
            }
        }
        if (usable == 0) {
            fail("no bigtp runtime classes found in " + runtimeDir);
            return dump();
        }

        if (entries.containsKey("JinRyuu/JRMCore/JRMCoreH.class")) {
            patchJrmcore(entries);
        } else if (entries.containsKey("kamkeel/npcdbc/data/dbcdata/DBCData.class")) {
            patchNpcdbc(entries);
        } else if (entries.containsKey(DBC_DISPLAY + ".class")) {
            log.add("Dragon Block C: no TP storage site; only the HUD read changes");
            retargetDisplayClasses(entries, new String[] {DBC_DISPLAY});
        } else {
            fail("unrecognised input JAR: no known mod marker found");
        }
        if (!failures.isEmpty()) {
            return dump();
        }

        // Inject the runtime only into the jars whose patched bytecode actually calls it. The
        // Dragon Block C JAR only changes a field read, so it stays free of dead classes.
        if (referencesRuntime(entries)) {
            int injected = 0;
            for (Map.Entry<String, byte[]> e : runtime.entrySet()) {
                if (e.getKey().startsWith("bigtp/") && e.getKey().endsWith(".class")) {
                    entries.put(e.getKey(), e.getValue());
                    injected++;
                }
            }
            log.add("runtime classes injected: " + injected);
        } else {
            log.add("runtime not referenced by this jar; not injected");
        }

        write(out, entries);
        log.add("output written: " + outPath + " (" + out.length() + " bytes)");
        log.add("output sha256: " + sha256(out.toPath()));
        return dump();
    }

    // -------------------------------------------------------------- patch steps

    private void patchJrmcore(Map<String, byte[]> entries) {
        for (String name : PATCHED_CLASSES) {
            ClassNode cn = readClass(entries, name);
            if (cn == null) {
                fail("baseline is missing required class: " + name);
                continue;
            }
            nodes.put(name, cn);
            originalBytes.put(name, entries.get(name + ".class"));
        }
        if (!failures.isEmpty()) {
            return;
        }
        patchRoundMethods(entries);
        patchPStats2(entries);
        patchPStatsHandler(entries);
        patchJrmcoreHelpers(entries);
        patchPacHanC(entries);
        if (enabled("command")) {
            patchCommand(entries);
        }
        if (enabled("migration")) {
            patchMigrationAndRegen(entries);
        }
        if (enabled("reward")) {
            patchRewardSites(entries);
        }
        if (enabled("sync")) {
            patchSyncSites(entries);
            patchHandleTickSync(entries);
        }
        if (enabled("legacy")) {
            substituteLegacyWrites(entries);
            patchAttributeUpgrade(entries);
            patchSkillLearnSync(entries);
            patchSpendSyncs(entries);
        }
        if (enabled("gui")) {
            retargetDisplayClasses(entries, JRMCORE_DISPLAY);
        }
        patchLoginSync(entries);

        for (String name : modified) {
            entries.put(name + ".class", writeClass(name, nodes.get(name)));
        }
        log.add("classes rewritten: " + modified.size());
    }

    /** Marks a class as modified in the single write-back pass. */
    private void mark(String internalName) {
        modified.add(internalName);
    }

    /**
     * Rewrites the two 3-argument rounding methods to {@link bigtp.core.SafeRound}.
     *
     * <p>Root cause of the stat-sheet crash: {@code StatSheetGui} divides by {@code attrs[2]}, so a
     * zero attribute produces {@code Infinity}/{@code NaN}, and the stock body's
     * {@code new BigDecimal(Double.toString(v))} throws {@code NumberFormatException} because
     * {@code BigDecimal(String)} rejects {@code "Infinity"} and {@code "NaN"}.
     *
     * <p>The 2-argument overloads are left alone: they only widen and delegate, so they inherit the
     * fix. For every finite input the new body performs the same {@code BigDecimal} operation on the
     * same string, so behaviour is unchanged for all values that worked before.
     */
    private void patchRoundMethods(Map<String, byte[]> entries) {
        ClassNode h = nodes.get("JinRyuu/JRMCore/JRMCoreH");
        if (h == null) {
            return;
        }
        int patched = 0;
        MethodNode d = find(h, "round", "(DII)D");
        if (d == null) {
            fail("round patch: round(double,int,int) not found");
        } else {
            replaceRoundBody(d, new VarInsnNode(DLOAD, 0), ILOAD, 2, ILOAD, 3,
                    new MethodInsnNode(INVOKESTATIC, ROUND, "round", "(DII)D", false),
                    new InsnNode(DRETURN), 4);
            patched++;
        }
        MethodNode f = find(h, "round", "(FII)F");
        if (f == null) {
            fail("round patch: round(float,int,int) not found");
        } else {
            replaceRoundBody(f, new VarInsnNode(FLOAD, 0), ILOAD, 1, ILOAD, 2,
                    new MethodInsnNode(INVOKESTATIC, ROUND, "round", "(FII)F", false),
                    new InsnNode(FRETURN), 3);
            patched++;
        }
        if (patched == 2) {
            mark(h.name);
            log.add("JRMCoreH.round: non-finite inputs no longer reach BigDecimal(String)");
        }
    }

    private void replaceRoundBody(MethodNode mn, VarInsnNode value, int scaleOp, int scaleSlot,
            int modeOp, int modeSlot, MethodInsnNode call, InsnNode ret, int maxStack) {
        mn.instructions.clear();
        if (mn.tryCatchBlocks != null) {
            mn.tryCatchBlocks.clear();
        }
        if (mn.localVariables != null) {
            mn.localVariables.clear();
        }
        mn.instructions.add(value);
        mn.instructions.add(new VarInsnNode(scaleOp, scaleSlot));
        mn.instructions.add(new VarInsnNode(modeOp, modeSlot));
        mn.instructions.add(call);
        mn.instructions.add(ret);
        mn.maxStack = maxStack;
    }

    /** Adds the long payload to the stats packet and switches it to a 64-bit wire field. */
    private void patchPStats2(Map<String, byte[]> entries) {
        ClassNode cn = nodes.get("JinRyuu/JRMCore/p/JRMCorePStats2");
        if (cn == null) {
            return;
        }
        cn.fields.add(new FieldNode(ACC_PUBLIC, "curTPLong", "J", null, null));

        // Constructor that accepts the authoritative long.
        MethodNode ctor = new MethodNode(ACC_PUBLIC, "<init>", "(JIB[I)V", null, null);
        InsnList b = ctor.instructions;
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new FieldInsnNode(GETSTATIC, "JinRyuu/JRMCore/JRMCoreH", "PlyrAttrbts", "[I"));
        b.add(new InsnNode(ARRAYLENGTH));
        b.add(new IntInsnNode(NEWARRAY, T_INT));
        b.add(new FieldInsnNode(PUTFIELD, cn.name, "PlyrAttrbts", "[I"));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new VarInsnNode(LLOAD, 1));
        b.add(new FieldInsnNode(PUTFIELD, cn.name, "curTPLong", "J"));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new VarInsnNode(LLOAD, 1));
        b.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "mirror", "(J)I", false));
        b.add(new FieldInsnNode(PUTFIELD, cn.name, "curTP", "I"));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new VarInsnNode(ILOAD, 3));
        b.add(new FieldInsnNode(PUTFIELD, cn.name, "curExp", "I"));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new VarInsnNode(ILOAD, 4));
        b.add(new FieldInsnNode(PUTFIELD, cn.name, "align", "B"));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new VarInsnNode(ALOAD, 5));
        b.add(new FieldInsnNode(PUTFIELD, cn.name, "PlyrAttrbts", "[I"));
        b.add(new InsnNode(RETURN));
        cn.methods.add(ctor);

        MethodNode legacyCtor = find(cn, "<init>", "(IIB[I)V");
        if (legacyCtor != null) {
            // Keep the existing constructor consistent with the new authority field.
            InsnList il = legacyCtor.instructions;
            for (AbstractInsnNode n = il.getFirst(); n != null; n = n.getNext()) {
                if (n.getOpcode() == PUTFIELD && "curTP".equals(((FieldInsnNode) n).name)) {
                    InsnList add = new InsnList();
                    add.add(new VarInsnNode(ALOAD, 0));
                    add.add(new VarInsnNode(ALOAD, 0));
                    add.add(new FieldInsnNode(GETFIELD, cn.name, "curTP", "I"));
                    add.add(new InsnNode(I2L));
                    add.add(new FieldInsnNode(PUTFIELD, cn.name, "curTPLong", "J"));
                    il.insert(n, add);
                    break;
                }
            }
        }

        MethodNode toBytes = find(cn, "toBytes", "(Lio/netty/buffer/ByteBuf;)V");
        if (toBytes == null) {
            fail("JRMCorePStats2.toBytes not found");
        } else {
            boolean ok = replaceGetterAndCall(toBytes, cn.name, "curTP", "I", "curTPLong", "J",
                    "io/netty/buffer/ByteBuf", "writeInt", "(I)Lio/netty/buffer/ByteBuf;",
                    "writeLong", "(J)Lio/netty/buffer/ByteBuf;");
            if (!ok) {
                fail("JRMCorePStats2.toBytes: expected writeInt(curTP) not found");
            } else {
                // Version header: magic + layout version, written before the payload so the peer
                // can tell a 64-bit BigTP packet from the stock 32-bit one.
                InsnList header = new InsnList();
                header.add(new VarInsnNode(ALOAD, 1));
                header.add(new LdcInsnNode(Integer.valueOf(Protocol.MAGIC)));
                header.add(new MethodInsnNode(INVOKEVIRTUAL, "io/netty/buffer/ByteBuf", "writeInt",
                        "(I)Lio/netty/buffer/ByteBuf;", false));
                header.add(new InsnNode(POP));
                header.add(new VarInsnNode(ALOAD, 1));
                header.add(new LdcInsnNode(Integer.valueOf(Protocol.CURRENT_VERSION)));
                header.add(new MethodInsnNode(INVOKEVIRTUAL, "io/netty/buffer/ByteBuf", "writeInt",
                        "(I)Lio/netty/buffer/ByteBuf;", false));
                header.add(new InsnNode(POP));
                toBytes.instructions.insert(header);
                log.add("patched JRMCorePStats2.toBytes: protocol header " + Protocol.describe());
            }
        }

        MethodNode fromBytes = find(cn, "fromBytes", "(Lio/netty/buffer/ByteBuf;)V");
        if (fromBytes == null) {
            fail("JRMCorePStats2.fromBytes not found");
        } else {
            boolean ok = replaceCallAndSetter(fromBytes, cn.name, "readInt", "()I",
                    "io/netty/buffer/ByteBuf.readInt()I", "curTP", "I",
                    "readLong", "()J", "io/netty/buffer/ByteBuf.readLong()J", "curTPLong", "J");
            if (!ok) {
                fail("JRMCorePStats2.fromBytes: expected readInt/curTP not found");
            } else {
                // The mirror must be derived from the long that was just read, not from the
                // stale field, so the block goes right after "putfield curTPLong".
                AbstractInsnNode longStore = null;
                for (AbstractInsnNode n = fromBytes.instructions.getFirst(); n != null; n = n.getNext()) {
                    if (n instanceof FieldInsnNode) {
                        FieldInsnNode f = (FieldInsnNode) n;
                        if (f.getOpcode() == PUTFIELD && "curTPLong".equals(f.name)
                                && "J".equals(f.desc)) {
                            longStore = n;
                            break;
                        }
                    }
                }
                if (longStore == null) {
                    fail("JRMCorePStats2.fromBytes: curTPLong store not found");
                } else {
                    InsnList insert = new InsnList();
                    insert.add(new VarInsnNode(ALOAD, 0));
                    insert.add(new VarInsnNode(ALOAD, 0));
                    insert.add(new FieldInsnNode(GETFIELD, cn.name, "curTPLong", "J"));
                    insert.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "mirror", "(J)I", false));
                    insert.add(new FieldInsnNode(PUTFIELD, cn.name, "curTP", "I"));
                    fromBytes.instructions.insert(longStore, insert);

                    // Validate the version header before the first field is read. On a mismatch
                    // the method throws a ProtocolException with a readable reason, so no field
                    // is ever assigned from bytes written by an incompatible peer.
                    InsnList check = new InsnList();
                    check.add(new VarInsnNode(ALOAD, 1));
                    check.add(new MethodInsnNode(INVOKEVIRTUAL, "io/netty/buffer/ByteBuf",
                            "readableBytes", "()I", false));
                    // The attribute array is allocated by the no-arg constructor, so its length is
                    // the exact size the frame must have. Passing the array (not the count) keeps
                    // a null array from turning into an NPE inside the patched packet.
                    check.add(new VarInsnNode(ALOAD, 0));
                    check.add(new FieldInsnNode(GETFIELD, cn.name, "PlyrAttrbts", "[I"));
                    check.add(new MethodInsnNode(INVOKESTATIC, PROTOCOL, "checkFrameSize",
                            "(I[I)V", false));
                    check.add(new VarInsnNode(ALOAD, 1));
                    check.add(new MethodInsnNode(INVOKEVIRTUAL, "io/netty/buffer/ByteBuf", "readInt",
                            "()I", false));
                    check.add(new MethodInsnNode(INVOKESTATIC, PROTOCOL, "checkMagic",
                            "(I)V", false));
                    check.add(new VarInsnNode(ALOAD, 1));
                    check.add(new MethodInsnNode(INVOKEVIRTUAL, "io/netty/buffer/ByteBuf", "readInt",
                            "()I", false));
                    check.add(new MethodInsnNode(INVOKESTATIC, PROTOCOL, "checkVersion",
                            "(I)V", false));
                    fromBytes.instructions.insert(check);
                    log.add("patched JRMCorePStats2.fromBytes: header validated before the payload");
                }
            }
        }
        mark(cn.name);
        log.add("patched JRMCorePStats2: curTPLong (J) added, wire field is 64-bit");
    }

    /** Points the packet handler at the 64-bit payload and the long handler overload. */
    private void patchPStatsHandler(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/p/JRMCorePStats2$Handler";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        int fieldSwaps = 0;
        int calls = 0;
        for (MethodNode mn : cn.methods) {
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof FieldInsnNode) {
                    FieldInsnNode f = (FieldInsnNode) n;
                    if ("curTP".equals(f.name) && "I".equals(f.desc)) {
                        f.name = "curTPLong";
                        f.desc = "J";
                        fieldSwaps++;
                    }
                } else if (n instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) n;
                    if ("handleStats2".equals(m.name)
                            && ("(IIB[I" + "L" + PLAYER + ";)V").equals(m.desc)) {
                        m.name = "handleStats2L";
                        m.desc = "(JIB[I" + "L" + PLAYER + ";)V";
                        calls++;
                    }
                }
            }
        }
        if (fieldSwaps != 1 || calls != 1) {
            fail("JRMCorePStats2$Handler: expected 1 field swap and 1 handler call, got "
                    + fieldSwaps + "/" + calls);
            return;
        }
        mark(name);
        log.add("patched JRMCorePStats2$Handler: consumes 64-bit TP");
    }

    /** Adds the long balance field plus the long stats sender. */
    private void patchJrmcoreHelpers(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/JRMCoreH";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        cn.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC, "curTPLong", "J", null, null));

        MethodNode send = new MethodNode(ACC_PUBLIC | ACC_STATIC, "Stats2L",
                "(L" + PLAYER + ";JIB[I)V", null, null);
        InsnList b = send.instructions;
        b.add(new TypeInsnNode(NEW, "JinRyuu/JRMCore/p/JRMCorePStats2"));
        b.add(new InsnNode(DUP));
        b.add(new VarInsnNode(LLOAD, 1));
        b.add(new VarInsnNode(ILOAD, 3));
        b.add(new VarInsnNode(ILOAD, 4));
        b.add(new VarInsnNode(ALOAD, 5));
        b.add(new MethodInsnNode(INVOKESPECIAL, "JinRyuu/JRMCore/p/JRMCorePStats2", "<init>",
                "(JIB[I)V", false));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new TypeInsnNode(CHECKCAST, "net/minecraft/entity/player/EntityPlayerMP"));
        b.add(new MethodInsnNode(INVOKESTATIC, "JinRyuu/JRMCore/p/PD", "sendTo",
                "(Lcpw/mods/fml/common/network/simpleimpl/IMessage;"
                        + "Lnet/minecraft/entity/player/EntityPlayerMP;)V", false));
        b.add(new InsnNode(RETURN));
        cn.methods.add(send);

        mark(name);
        log.add("patched JRMCoreH: curTPLong field + Stats2L sender");
    }

    /** Adds the client handler overload that accepts a 64-bit balance. */
    private void patchPacHanC(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/JRMCorePacHanC";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        MethodNode handler = new MethodNode(ACC_PUBLIC, "handleStats2L",
                "(JIB[IL" + PLAYER + ";)V", null, null);
        InsnList b = handler.instructions;
        b.add(new VarInsnNode(LLOAD, 1));
        b.add(new FieldInsnNode(PUTSTATIC, "JinRyuu/JRMCore/JRMCoreH", "curTPLong", "J"));
        b.add(new VarInsnNode(ALOAD, 0));
        b.add(new VarInsnNode(LLOAD, 1));
        b.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "mirror", "(J)I", false));
        b.add(new VarInsnNode(ILOAD, 3));
        b.add(new VarInsnNode(ILOAD, 4));
        b.add(new VarInsnNode(ALOAD, 5));
        b.add(new VarInsnNode(ALOAD, 6));
        b.add(new MethodInsnNode(INVOKEVIRTUAL, name, "handleStats2",
                "(IIB[IL" + PLAYER + ";)V", false));
        b.add(new InsnNode(RETURN));
        cn.methods.add(handler);

        mark(name);
        log.add("patched JRMCorePacHanC: handleStats2L (long) added");
    }

    /** Rewrites the /jrmctp add and take writes to exact 64-bit operations. */
    private void patchCommand(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/ComJrmctp";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        MethodNode mn = find(cn, "func_71515_b",
                "(Lnet/minecraft/command/ICommandSender;[Ljava/lang/String;)V");
        if (mn == null) {
            fail("ComJrmctp.func_71515_b not found");
            return;
        }
        // Neutralise the per-invocation 2b ceiling on the amount argument: turn each IFLE/IFGE
        // (whose preceding real instruction is LCMP) into a POP, and the following getMaxTP into a
        // GOTO with the original target. This keeps the instruction count and stack height correct
        // (IFLE pops the int; POP does the same) while making the clamping body unreachable.
        java.util.List<org.objectweb.asm.tree.AbstractInsnNode[]> _pairs = new java.util.ArrayList<org.objectweb.asm.tree.AbstractInsnNode[]>();
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof org.objectweb.asm.tree.JumpInsnNode) {
                org.objectweb.asm.tree.JumpInsnNode j = (org.objectweb.asm.tree.JumpInsnNode) n;
                AbstractInsnNode prev = previousReal(n);
                // Only the clamps compare against getMaxTP (an I2L of getMaxTP sits just before
                // the LCMP). The sign-detection branch compares against LCONST_0 and must keep
                // its original control flow, otherwise negative amounts are misclassified.
                AbstractInsnNode beforeLcmp = (prev != null && prev.getOpcode() == LCMP)
                        ? previousReal(prev) : null;
                boolean clampComparison = beforeLcmp != null && beforeLcmp.getOpcode() == I2L;
                if (clampComparison
                        && (j.getOpcode() == IFLE || j.getOpcode() == IFGE)) {
                    AbstractInsnNode nxt = nextReal(n);
                    if (nxt != null) {
                        _pairs.add(new org.objectweb.asm.tree.AbstractInsnNode[] { j, nxt });
                    }
                }
            }
        }
        for (org.objectweb.asm.tree.AbstractInsnNode[] pair : _pairs) {
            org.objectweb.asm.tree.JumpInsnNode j = (org.objectweb.asm.tree.JumpInsnNode) pair[0];
            mn.instructions.set(j, new InsnNode(POP));
            mn.instructions.set(pair[1], new org.objectweb.asm.tree.JumpInsnNode(GOTO, j.label));
        }
        // Neutralise the dead total-clamp in the add path: the second store of 1 into local 17
        // is what makes the message report a clamped value; force it to 0 so the message always
        // reports the real amount added. Done in place to keep frames valid.
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == ICONST_1) {
                AbstractInsnNode nxt = nextReal(n);
                if (nxt instanceof VarInsnNode && nxt.getOpcode() == ISTORE
                        && ((VarInsnNode) nxt).var == 17) {
                    mn.instructions.set(n, new InsnNode(ICONST_0));
                }
            }
        }
        log.add("ComJrmctp: amount clamp neutralised, dead total-clamp store forced to 0");
        // The confirmation messages print Integer.valueOf((int) amount), which turns large
        // values into negatives. Print the long amount instead.
        java.util.List<AbstractInsnNode> _l2iSites = new java.util.ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == L2I) {
                AbstractInsnNode nxt = nextReal(n);
                if (nxt instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) nxt;
                    if ("java/lang/Integer".equals(m.owner) && "valueOf".equals(m.name)
                            && "(I)Ljava/lang/Integer;".equals(m.desc)) {
                        _l2iSites.add(n);
                    }
                }
            }
        }
        for (AbstractInsnNode site : _l2iSites) {
            AbstractInsnNode nxt = nextReal(site);
            mn.instructions.remove(site);
            MethodInsnNode m = (MethodInsnNode) nxt;
            m.owner = "java/lang/Long";
            m.name = "valueOf";
            m.desc = "(J)Ljava/lang/Long;";
        }
        log.add("ComJrmctp: " + _l2iSites.size() + " command message(s) switched to Long.valueOf");
        // The reported amount is still derived from the 32-bit mirror (local 13) and getMaxTP(),
        // so a large /jrmctp announced 2147483647. Feed those messages the tracked 64-bit
        // amount instead.
        int reported = replaceMessageAmount(mn, "TP take away %s success %s", "lastWriteAmount");
        reported += replaceMessageAmount(mn, "TP adding %s success for %s", "gainReportBase");
        if (reported != 2) {
            fail("ComJrmctp: expected 2 confirmation messages, found " + reported);
            return;
        }
        log.add("ComJrmctp: confirmation messages report the 64-bit amount");
        try {
            patchCommandWrites(mn);
        } catch (IllegalStateException ex) {
            fail("ComJrmctp: " + ex.getMessage());
            return;
        }
        log.add("ComJrmctp: take guard compares the 64-bit balance with LLOAD 6 before the spend");
        // Update the stale usage text to reflect the 64-bit limit.
        String oldUsage = "Maximum TP is 1 000 000 000";
        String newUsage = "Maximum TP is 9.223.372.036.854.775.807 (Long.MAX_VALUE)";
        for (FieldNode f : cn.fields) {
            if (f.value instanceof String) {
                String v = (String) f.value;
                if (v.contains(oldUsage)) {
                    f.value = v.replace(oldUsage, newUsage);
                }
            }
        }
        for (MethodNode m : cn.methods) {
            if (m.instructions == null) {
                continue;
            }
            for (AbstractInsnNode ins = m.instructions.getFirst(); ins != null; ins = ins.getNext()) {
                if (ins instanceof LdcInsnNode) {
                    LdcInsnNode ldc = (LdcInsnNode) ins;
                    if (ldc.cst instanceof String) {
                        String v = (String) ldc.cst;
                        if (v.contains(oldUsage)) {
                            ldc.cst = v.replace(oldUsage, newUsage);
                        }
                    }
                }
            }
        }
        mark(name);
        log.add("patched ComJrmctp: /jrmctp add|take operate on the 64-bit balance + client HUD sync + usage text");
    }

    /**
     * Inserts the balance guard and rewrites the take/add writes in the real command method.
     *
     * <p>Every precondition is treated as mandatory. A previous version skipped the guard when
     * the take site was not found, which produced a patched JAR that silently kept the old
     * success message; this method now refuses to continue instead. The same applies to a
     * missing return: jumping to a label that was never inserted is invalid bytecode.
     *
     * <p>The amount is local 6, the slot filled by {@code Long.parseLong(args[0])}. Both the
     * guard and the tracked spend read that exact slot; the local is verified here rather than
     * assumed.
     *
     * @throws IllegalStateException when the method is not the expected shape or the guard is
     *         not present in the result
     */
    static void patchCommandWrites(MethodNode mn) {
        if (!hasParsedLongAmount(mn, 6)) {
            throw new IllegalStateException("local 6 is not the amount parsed by Long.parseLong");
        }
        String[] takeWrite = {
            "ALOAD 12", "LDC " + TP, "ILOAD 14",
            "INVOKEVIRTUAL " + NBT + "." + SET_INT_NBT + "(Ljava/lang/String;I)V"
        };
        List<AbstractInsnNode> takeMatch = matchAt(mn.instructions, takeWrite);
        if (takeMatch == null || takeMatch.isEmpty()) {
            throw new IllegalStateException("take write (ALOAD 12/LDC " + TP
                    + "/ILOAD 14/setInt) not found; refusing to patch without the guard");
        }
        AbstractInsnNode lastRet = lastReturn(mn);
        if (lastRet == null) {
            throw new IllegalStateException("no RETURN to anchor the guard's end label");
        }
        LabelNode endLabel = new LabelNode();
        mn.instructions.insertBefore(lastRet, endLabel);

        InsnList guard = new InsnList();
        guard.add(new VarInsnNode(ALOAD, 12));
        guard.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "read",
                "(L" + NBT + ";)J", false));
        guard.add(new VarInsnNode(LLOAD, 6));
        guard.add(new InsnNode(LCMP));
        LabelNode proceed = new LabelNode();
        guard.add(new JumpInsnNode(IFGE, proceed));
        // Refusal branch: tell the sender why the command did nothing instead of returning
        // silently. Stack: sender, requested amount, current balance.
        guard.add(new VarInsnNode(ALOAD, 1));
        guard.add(new VarInsnNode(LLOAD, 6));
        guard.add(new VarInsnNode(ALOAD, 12));
        guard.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "read",
                "(L" + NBT + ";)J", false));
        guard.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "notifyInsufficient",
                "(Lnet/minecraft/command/ICommandSender;JJ)V", false));
        guard.add(new JumpInsnNode(GOTO, endLabel));
        guard.add(proceed);
        mn.instructions.insertBefore(takeMatch.get(0), guard);

        // take: new = old - amount, then push the new balance to the client so the HUD
        // does not wait for the next periodic stats2 packet.
        int take = replaceSequence(mn, takeWrite, writeAndSync("spendTracked"));
        // add: new = old + amount, no legacy 2e9 ceiling, then sync the client HUD.
        int add = replaceSequence(mn, new String[] {
            "ALOAD 12", "LDC " + TP, "ILOAD 16",
            "INVOKEVIRTUAL " + NBT + "." + SET_INT_NBT + "(Ljava/lang/String;I)V"
        }, writeAndSync("gainTracked"));
        if (take != 1 || add != 1) {
            throw new IllegalStateException("expected one take and one add write, got "
                    + take + "/" + add);
        }
        // Prove the guard survived the rewrite in the instruction list that will be written.
        if (!hasTakeGuard(mn)) {
            throw new IllegalStateException("take guard missing from the patched bytecode");
        }
        if (!tracksLongAmount(mn, "spendTracked") || !tracksLongAmount(mn, "gainTracked")) {
            throw new IllegalStateException("tracked write does not receive LLOAD 6");
        }
    }

    /** True when {@code var} is stored directly from {@code Long.parseLong}. */
    static boolean hasParsedLongAmount(MethodNode mn, int var) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != LSTORE || ((VarInsnNode) n).var != var) {
                continue;
            }
            AbstractInsnNode prev = previousReal(n);
            for (int i = 0; i < 4 && prev != null; i++) {
                if (prev instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) prev;
                    if ("java/lang/Long".equals(m.owner) && "parseLong".equals(m.name)) {
                        return true;
                    }
                }
                prev = previousReal(prev);
            }
        }
        return false;
    }

    /** Last {@code RETURN} in the method, or {@code null}. */
    static AbstractInsnNode lastReturn(MethodNode mn) {
        for (AbstractInsnNode n = mn.instructions.getLast(); n != null; n = n.getPrevious()) {
            if (n.getOpcode() == RETURN) {
                return n;
            }
        }
        return null;
    }

    /**
     * True when the patched method contains exactly one take guard:
     * {@code TpAccess.read(nbt); LLOAD 6; LCMP; IFGE proceed; GOTO end}, with {@code end}
     * immediately before a {@code RETURN}.
     */
    static boolean hasTakeGuard(MethodNode mn) {
        int guards = 0;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if (!ACCESS.equals(m.owner) || !"read".equals(m.name)
                    || !("(L" + NBT + ";)J").equals(m.desc)) {
                continue;
            }
            AbstractInsnNode load = nextReal(n);
            if (!(load instanceof VarInsnNode) || load.getOpcode() != LLOAD
                    || ((VarInsnNode) load).var != 6) {
                continue;
            }
            AbstractInsnNode cmp = nextReal(load);
            if (cmp == null || cmp.getOpcode() != LCMP) {
                continue;
            }
            AbstractInsnNode branch = nextReal(cmp);
            if (!(branch instanceof JumpInsnNode) || branch.getOpcode() != IFGE) {
                continue;
            }
            AbstractInsnNode sender = nextReal(branch);
            if (!(sender instanceof VarInsnNode) || sender.getOpcode() != ALOAD
                    || ((VarInsnNode) sender).var != 1) {
                continue;
            }
            AbstractInsnNode requested = nextReal(sender);
            if (!(requested instanceof VarInsnNode) || requested.getOpcode() != LLOAD
                    || ((VarInsnNode) requested).var != 6) {
                continue;
            }
            AbstractInsnNode tag = nextReal(requested);
            if (!(tag instanceof VarInsnNode) || tag.getOpcode() != ALOAD
                    || ((VarInsnNode) tag).var != 12) {
                continue;
            }
            AbstractInsnNode balance = nextReal(tag);
            if (!(balance instanceof MethodInsnNode) || !ACCESS.equals(
                    ((MethodInsnNode) balance).owner) || !"read".equals(
                    ((MethodInsnNode) balance).name)) {
                continue;
            }
            AbstractInsnNode notice = nextReal(balance);
            if (!(notice instanceof MethodInsnNode) || !ACCESS.equals(
                    ((MethodInsnNode) notice).owner)
                    || !"notifyInsufficient".equals(((MethodInsnNode) notice).name)
                    || !"(Lnet/minecraft/command/ICommandSender;JJ)V".equals(
                            ((MethodInsnNode) notice).desc)) {
                continue;
            }
            AbstractInsnNode skip = nextReal(notice);
            if (!(skip instanceof JumpInsnNode) || skip.getOpcode() != GOTO) {
                continue;
            }
            AbstractInsnNode afterEnd = ((JumpInsnNode) skip).label.getNext();
            while (afterEnd != null && afterEnd.getOpcode() < 0) {
                afterEnd = afterEnd.getNext();
            }
            if (afterEnd != null && afterEnd.getOpcode() == RETURN) {
                guards++;
            }
        }
        return guards == 1;
    }

    /** True when the guard's refusal branch sends exactly one clear notice. */
    static boolean hasInsufficientNotice(MethodNode mn) {
        int notices = 0;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) n;
                if (ACCESS.equals(m.owner) && "notifyInsufficient".equals(m.name)) {
                    notices++;
                }
            }
        }
        return notices == 1 && hasTakeGuard(mn);
    }

    /** True when the tracked write is called with {@code LLOAD 6} (the parsed amount). */
    static boolean tracksLongAmount(MethodNode mn, String writeOp) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if (!ACCESS.equals(m.owner) || !writeOp.equals(m.name)) {
                continue;
            }
            AbstractInsnNode load = previousReal(m);
            if (load instanceof VarInsnNode && load.getOpcode() == LLOAD
                    && ((VarInsnNode) load).var == 6) {
                return true;
            }
        }
        return false;
    }

    /**
     * Points the amount argument of a /jrmctp confirmation message at a 64-bit helper.
     *
     * <p>The stock message loads the 32-bit mirror into local 13 and widens it with I2L. That
     * pair is replaced by a static call returning the same stack shape (a long), so the
     * surrounding arithmetic and the stack map frames stay valid.
     */
    private int replaceMessageAmount(MethodNode mn, String message, String helper) {
        AbstractInsnNode anchor = null;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof org.objectweb.asm.tree.LdcInsnNode
                    && message.equals(((org.objectweb.asm.tree.LdcInsnNode) n).cst)) {
                anchor = n;
                break;
            }
        }
        if (anchor == null) {
            return 0;
        }
        AbstractInsnNode n = anchor;
        for (int i = 0; i < 60 && n != null; i++, n = nextReal(n)) {
            if (n.getOpcode() != ILOAD || ((VarInsnNode) n).var != 13) {
                continue;
            }
            AbstractInsnNode nxt = nextReal(n);
            if (nxt == null || nxt.getOpcode() != I2L) {
                continue;
            }
            mn.instructions.set(n, new MethodInsnNode(INVOKESTATIC, ACCESS, helper, "()J", false));
            mn.instructions.remove(nxt);
            return 1;
        }
        return 0;
    }

    /**
     * Builds the replacement for a /jrmctp write: the 64-bit write itself followed by a
     * Stats2 push so the client HUD refreshes immediately instead of waiting for the next
     * periodic stats2 packet. {@code writeOp} is {@code "gainTracked"} or {@code "spendTracked"}.
     */
    private static AbstractInsnNode[] writeAndSync(String writeOp) {
        java.util.List<AbstractInsnNode> out = new java.util.ArrayList<AbstractInsnNode>();
        out.addAll(java.util.Arrays.asList(AsmSpec.emit(
            "ALOAD 12",
            "LLOAD 6",
            "INVOKESTATIC " + ACCESS + "." + writeOp + "(L" + NBT + ";J)V"
        )));
        out.addAll(java.util.Arrays.asList(AsmSpec.emit(syncInstructions())));
        return out.toArray(new AbstractInsnNode[0]);
    }

    /** Instructions that push the current TP (and the rest of the stats) to the client. */
    private static String[] syncInstructions() {
        return new String[] {
            "ALOAD 9",
            "ICONST_0",
            "ALOAD 12",
            "LDC jrmcExp",
            "INVOKEVIRTUAL " + NBT + ".func_74771_c(Ljava/lang/String;)B",
            "ALOAD 12",
            "LDC jrmcAlign",
            "INVOKEVIRTUAL " + NBT + ".func_74771_c(Ljava/lang/String;)B",
            "ALOAD 9",
            "INVOKESTATIC JinRyuu/JRMCore/JRMCoreH.PlyrAttrbts(Lnet/minecraft/entity/player/EntityPlayer;)[I",
            "INVOKESTATIC " + ACCESS + ".Stats2Compat(Lnet/minecraft/entity/player/EntityPlayer;IIB[I)V"
        };
    }

    /** Seeds the authority during legacy migration and keeps the regen gain exact. */
    private void patchMigrationAndRegen(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/JRMCoreComTickH";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        MethodNode mn = find(cn, "updatePlayersData",
                "(Lnet/minecraft/server/MinecraftServer;I"
                        + "Lnet/minecraft/entity/player/EntityPlayerMP;"
                        + "LJinRyuu/JRMCore/server/JGPlayerMP;L" + NBT + ";)V");
        if (mn == null) {
            fail("JRMCoreComTickH.updatePlayersData not found");
            return;
        }
        int migration = replaceSequence(mn, new String[] {
            "ALOAD 5", "LDC " + TP, "ILOAD 42",
            "INVOKEVIRTUAL " + NBT + "." + SET_INT_NBT + "(Ljava/lang/String;I)V"
        }, AsmSpec.emit(
            "ALOAD 5",
            "ILOAD 42",
            "I2L",
            "INVOKESTATIC " + ACCESS + ".set(L" + NBT + ";J)V"
        ));
        int regen = replaceSequence(mn, new String[] {
            "ALOAD 5", "LDC " + TP, "ILOAD 44",
            "INVOKEVIRTUAL " + NBT + "." + SET_INT_NBT + "(Ljava/lang/String;I)V"
        }, AsmSpec.emit(
            "ALOAD 5",
            "ILOAD 42",
            "I2L",
            "INVOKESTATIC " + ACCESS + ".gain(L" + NBT + ";J)V"
        ));
        if (migration != 1 || regen != 1) {
            fail("JRMCoreComTickH: expected one migration and one regen write, got "
                    + migration + "/" + regen);
            return;
        }
        // The one-shot login push can land before the client's stat sheet exists; resync
        // periodically so the HUD and attribute buttons work on the first join.
        InsnList sync = new InsnList();
        sync.add(new VarInsnNode(ALOAD, 3));
        sync.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "syncClientPeriodic",
                "(Lnet/minecraft/entity/player/EntityPlayer;)V", false));
        mn.instructions.insertBefore(mn.instructions.getFirst(), sync);
        mark(name);
        log.add("patched JRMCoreComTickH: legacy migration seeds the balance, regen is 64-bit");
    }

    /** Reward/collect paths that compute an absolute or additive total. */
    private void patchRewardSites(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/JRMCorePacHanS";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        MethodNode data = find(cn, "handleData",
                "(ILjava/lang/String;L" + PLAYER + ";)V");
        if (data == null) {
            fail("JRMCorePacHanS.handleData not found");
            return;
        }
        // Local 22 holds `current + delta` and is what the original writes; local 21 holds the
        // amount parsed from the packet. Verify that split before touching the instruction, so a
        // different layout fails here instead of silently adding a total to the balance.
        MethodInsnNode write = findTpWrite(data, 22);
        if (write == null) {
            fail("JRMCorePacHanS.handleData: additive TP write not found");
            return;
        }
        if (!isAdditiveTotalOf(data, 22, 21, write)) {
            fail("JRMCorePacHanS.handleData: local 21 is not the parsed TP delta");
            fail("  expected: ILOAD current; ILOAD 21; IADD; ISTORE 22, with 21 = Integer.parseInt(...)");
            fail("  and 22 must stay a total until the write (only IADD or getMaxTP feed it)");
            fail("  refusing to patch rather than guess which local holds the gain");
            return;
        }
        log.add("JRMCorePacHanS.handleData: local 21 confirmed as the delta, 22 as the new total");
        applyAdditiveWrite(write, 21, "gainCompat");
        int leftovers = countTpWrites(data);
        if (leftovers != 0) {
            fail("JRMCorePacHanS.handleData: " + leftovers
                    + " more direct TP write(s) survive; refusing a partial patch");
            return;
        }

        // The confirmation text prints the capped total from local 22. Point it at the 64-bit
        // balance so the message agrees with the HUD after a collect above the int ceiling.
        int nbtVar = nbtLocalOf(write);
        if (nbtVar < 0) {
            fail("JRMCorePacHanS.handleData: cannot identify the NBT local feeding the TP write");
            return;
        }
        // Scope the message rewrite to the block where local 22 still holds the total: it ends
        // at the next store into that local, where the method reuses the slot for another value.
        AbstractInsnNode end = nextStoreOf(data, write, 22);
        if (storesInto(write, end, nbtVar)) {
            fail("JRMCorePacHanS.handleData: local " + nbtVar
                    + " is overwritten after the write; refusing to reuse it");
            return;
        }
        int messages = retargetTotalMessages(data, write, end, 22, nbtVar);
        if (messages != 2) {
            fail("JRMCorePacHanS.handleData: expected 2 'now has' messages, rewrote " + messages);
            return;
        }
        int neutralised = neutraliseWastedClaim(data, write, end, 22);
        if (neutralised != 2) {
            fail("JRMCorePacHanS.handleData: expected 2 'gone wasted' checks, neutralised "
                    + neutralised);
            return;
        }
        mark(name);
        log.add("patched JRMCorePacHanS.handleData: TP collect adds to the 64-bit balance");
        log.add("patched JRMCorePacHanS.handleData: " + messages
                + " confirmation message(s) print the 64-bit balance");
        log.add("patched JRMCorePacHanS.handleData: 'gone wasted' claim suppressed ("
                + neutralised + " site(s))");
    }

    /**
     * Proves the arithmetic layout before any rewrite.
     *
     * <p>The original computes, in this order:
     * <pre>
     *   getInteger("jrmcTpint")  -&gt; ISTORE current
     *   Integer.parseInt(...)    -&gt; ISTORE delta
     *   ILOAD current; ILOAD delta; IADD; ISTORE total   // total = current + delta
     * </pre>
     *
     * <p>Returns false when either half is missing, so the caller can refuse instead of assuming
     * that {@code deltaVar} is a gain. A total read as a gain would add the whole balance on every
     * collect.
     */
    static boolean isAdditiveTotalOf(MethodNode mn, int totalVar, int deltaVar,
            AbstractInsnNode write) {
        AbstractInsnNode totalStore = null;
        AbstractInsnNode deltaStore = null;
        int baseVar = -1;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            int var = storedIntVar(n);
            if (var == totalVar && totalStore == null) {
                int base = sumOperand(n, deltaVar);
                if (base >= 0) {
                    totalStore = n;
                    baseVar = base;
                }
            } else if (var == deltaVar && deltaStore == null && isParsedInt(n)) {
                deltaStore = n;
            }
        }
        return totalStore != null && deltaStore != null
                && mn.instructions.indexOf(deltaStore) < mn.instructions.indexOf(totalStore)
                && readsStoredBalance(mn, baseVar)
                && onlyTotalsUntil(mn, totalVar, totalStore, write);
    }

    /** The local stored by an {@code ISTORE}, or -1 for any other instruction. */
    private static int storedIntVar(AbstractInsnNode n) {
        if (n instanceof VarInsnNode && n.getOpcode() == ISTORE) {
            return ((VarInsnNode) n).var;
        }
        return -1;
    }

    /** The local loaded by an {@code ILOAD}, or -1 for any other instruction. */
    private static int intLoadVar(AbstractInsnNode n) {
        if (n instanceof VarInsnNode && n.getOpcode() == ILOAD) {
            return ((VarInsnNode) n).var;
        }
        return -1;
    }

    /** True when {@code n} is {@code ILOAD var}. */
    private static boolean isIntLoad(AbstractInsnNode n, int var) {
        return intLoadVar(n) == var;
    }

    /**
     * The operand of the {@code IADD} feeding {@code store} that is not {@code deltaVar}.
     *
     * <p>{@code delta + delta} is rejected: it proves nothing about a total.
     *
     * @return that local, or -1 when the store is not an {@code IADD} of the delta and one other
     *         local
     */
    private static int sumOperand(AbstractInsnNode store, int deltaVar) {
        AbstractInsnNode add = previousReal(store);
        if (add == null || add.getOpcode() != IADD) {
            return -1;
        }
        AbstractInsnNode right = previousReal(add);
        AbstractInsnNode left = right == null ? null : previousReal(right);
        int l = intLoadVar(left);
        int r = intLoadVar(right);
        if (l == deltaVar && r >= 0 && r != deltaVar) {
            return r;
        }
        if (r == deltaVar && l >= 0 && l != deltaVar) {
            return l;
        }
        return -1;
    }

    /** True when the store is fed by {@code Integer.parseInt(...)}. */
    private static boolean isParsedInt(AbstractInsnNode store) {
        AbstractInsnNode feed = previousReal(store);
        for (int i = 0; i < PARSE_LOOKBACK && feed != null; i++) {
            if (feed instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) feed;
                if ("java/lang/Integer".equals(m.owner) && "parseInt".equals(m.name)) {
                    return true;
                }
            }
            feed = previousReal(feed);
        }
        return false;
    }

    /**
     * True when {@code totalVar} is never reused for an unrelated value before the write.
     *
     * <p>The original caps the total in place ({@code getMaxTP()} then {@code ISTORE 22}), so more
     * than one store is expected. Anything else feeding the local would mean the value being
     * written is no longer a total, and the message rewrite below would replace the wrong text.
     */
    private static boolean onlyTotalsUntil(MethodNode mn, int totalVar, AbstractInsnNode sumStore,
            AbstractInsnNode write) {
        for (AbstractInsnNode cur = sumStore.getNext(); cur != null && cur != write;
                cur = cur.getNext()) {
            if (storedIntVar(cur) != totalVar) {
                continue;
            }
            AbstractInsnNode prev = previousReal(cur);
            boolean cap = prev instanceof MethodInsnNode
                    && "JinRyuu/JRMCore/JRMCoreH".equals(((MethodInsnNode) prev).owner)
                    && "getMaxTP".equals(((MethodInsnNode) prev).name);
            if (!cap) {
                return false;
            }
        }
        return true;
    }

    /**
     * True when {@code var} is stored from {@code getInteger("jrmcTpint")}, i.e. the other operand
     * of the sum really is the balance currently on the player.
     */
    private static boolean readsStoredBalance(MethodNode mn, int var) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (storedIntVar(n) != var) {
                continue;
            }
            AbstractInsnNode feed = previousReal(n);
            for (int i = 0; i < 4 && feed != null; i++) {
                if (feed instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) feed;
                    if (NBT.equals(m.owner) && "func_74762_e".equals(m.name)) {
                        AbstractInsnNode arg = previousReal(m);
                        AbstractInsnNode tag = arg == null ? null : previousReal(arg);
                        if (arg instanceof LdcInsnNode && TP.equals(((LdcInsnNode) arg).cst)
                                && tag instanceof VarInsnNode && tag.getOpcode() == ALOAD) {
                            return true;
                        }
                    }
                }
                feed = previousReal(feed);
            }
        }
        return false;
    }

    /**
     * Rewires an additive write: reads the gain from {@code toVar} instead of the new total and
     * routes it through the additive shim. Descriptor and stack shape are unchanged.
     */
    /** The {@code setInt(NBT, "jrmcTpint", ILOAD fromVar)} call, without mutating it. */
    private static MethodInsnNode findTpWrite(MethodNode mn, int fromVar) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if (!NBT.equals(m.owner) || !SET_INT_NBT.equals(m.name)
                    || !"(Ljava/lang/String;I)V".equals(m.desc)) {
                continue;
            }
            AbstractInsnNode value = previousReal(n);
            AbstractInsnNode key = value == null ? null : previousReal(value);
            if (!(value instanceof VarInsnNode) || value.getOpcode() != ILOAD
                    || ((VarInsnNode) value).var != fromVar) {
                continue;
            }
            if (!(key instanceof LdcInsnNode) || !TP.equals(((LdcInsnNode) key).cst)) {
                continue;
            }
            return m;
        }
        return null;
    }

    /** Reads the gain from {@code toVar} and routes the write through the additive shim. */
    private static void applyAdditiveWrite(MethodInsnNode write, int toVar, String shim) {
        ((VarInsnNode) previousReal(write)).var = toVar;
        write.owner = ACCESS;
        write.name = shim;
        write.desc = "(L" + NBT + ";Ljava/lang/String;I)V";
        write.setOpcode(INVOKESTATIC);
        write.itf = false;
    }

    /**
     * Retargets the "and now has N" text from the capped total to the 64-bit balance.
     *
     * <p>Replaces {@code ILOAD totalVar; StringBuilder.append(I)} with
     * {@code ALOAD nbt; TpAccess.read(NBTTagCompound)J; StringBuilder.append(J)}: the stack still
     * goes from an empty-shaped builder to a builder, so nothing else changes.
     *
     * <p>Scanning stops at the first branch or return after the write, so unrelated uses of the
     * same local number in other blocks of this large method are not touched.
     */
    static int retargetTotalMessages(MethodNode mn, AbstractInsnNode from, AbstractInsnNode end,
            int totalVar, int nbtVar) {
        int n = 0;
        for (AbstractInsnNode cur = from.getNext(); cur != null && cur != end; ) {
            AbstractInsnNode next = cur.getNext();
            int opcode = cur.getOpcode();
            if (opcode == IRETURN || opcode == ARETURN || opcode == RETURN || opcode == ATHROW) {
                break;
            }
            if (isIntLoad(cur, totalVar)) {
                AbstractInsnNode call = nextRealBeforeFrame(cur);
                if (call instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) call;
                    if ("java/lang/StringBuilder".equals(m.owner) && "append".equals(m.name)
                            && "(I)Ljava/lang/StringBuilder;".equals(m.desc)) {
                        InsnList rep = new InsnList();
                        rep.add(new VarInsnNode(ALOAD, nbtVar));
                        rep.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "read",
                                "(L" + NBT + ";)J", false));
                        mn.instructions.insertBefore(cur, rep);
                        mn.instructions.remove(cur);
                        m.desc = "(J)Ljava/lang/StringBuilder;";
                        n++;
                    }
                }
            }
            cur = next;
        }
        return n;
    }

    /**
     * Suppresses the "and N has gone wasted!" branch of the confirmation message.
     *
     * <p>The original caps the total at {@code getMaxTP()} and reports the excess as wasted. The
     * 64-bit authority keeps that excess, so the claim is false. Rewriting the branch test to
     * {@code ICONST_0} makes it always take the plain {@code "\."} path: same stack shape, no dead
     * branch removal, and the text stays buildable by the untouched code that follows.
     *
     * @return how many branch tests were neutralised
     */
    static int neutraliseWastedClaim(MethodNode mn, AbstractInsnNode from,
            AbstractInsnNode end, int totalVar) {
        int wastedVar = wastedLocal(mn, totalVar);
        if (wastedVar < 0) {
            return 0;
        }
        int sites = 0;
        for (AbstractInsnNode cur = from.getNext(); cur != null && cur != end; ) {
            AbstractInsnNode next = cur.getNext();
            if (isIntLoad(cur, wastedVar)) {
                AbstractInsnNode branch = nextRealBeforeFrame(cur);
                if (branch != null && branch.getOpcode() == IFLE) {
                    mn.instructions.set(cur, new InsnNode(ICONST_0));
                    sites++;
                }
            }
            cur = next;
        }
        return sites;
    }

    /**
     * The local holding {@code total - getMaxTP()}, i.e. the reported excess.
     *
     * @return that local, or -1 when the shape is not present
     */
    private static int wastedLocal(MethodNode mn, int totalVar) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            int var = storedIntVar(n);
            if (var < 0) {
                continue;
            }
            AbstractInsnNode sub = previousReal(n);
            if (sub == null || sub.getOpcode() != ISUB) {
                continue;
            }
            AbstractInsnNode right = previousReal(sub);
            AbstractInsnNode left = right == null ? null : previousReal(right);
            if ((isMaxTpCall(right) && isIntLoad(left, totalVar))
                    || (isMaxTpCall(left) && isIntLoad(right, totalVar))) {
                return var;
            }
        }
        return -1;
    }

    private static boolean isMaxTpCall(AbstractInsnNode n) {
        if (!(n instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode m = (MethodInsnNode) n;
        return "JinRyuu/JRMCore/JRMCoreH".equals(m.owner) && "getMaxTP".equals(m.name);
    }

    /** Local holding the compound passed to the TP write, or -1. */
    private static int nbtLocalOf(MethodInsnNode write) {
        AbstractInsnNode value = previousReal(write);
        AbstractInsnNode key = value == null ? null : previousReal(value);
        AbstractInsnNode tag = key == null ? null : previousReal(key);
        if (tag instanceof VarInsnNode && tag.getOpcode() == ALOAD) {
            return ((VarInsnNode) tag).var;
        }
        return -1;
    }

    /** First store into {@code var} after {@code from}, or null. */
    static AbstractInsnNode nextStoreOf(MethodNode mn, AbstractInsnNode from, int var) {
        for (AbstractInsnNode cur = from.getNext(); cur != null; cur = cur.getNext()) {
            if (cur instanceof VarInsnNode && cur.getOpcode() >= ISTORE
                    && cur.getOpcode() <= ASTORE && ((VarInsnNode) cur).var == var) {
                return cur;
            }
        }
        return null;
    }

    /** True when the given local is stored again inside the window. */
    private static boolean storesInto(AbstractInsnNode from, AbstractInsnNode end, int var) {
        for (AbstractInsnNode cur = from.getNext(); cur != null && cur != end; cur = cur.getNext()) {
            if (cur instanceof VarInsnNode && cur.getOpcode() >= ISTORE
                    && cur.getOpcode() <= ASTORE && ((VarInsnNode) cur).var == var) {
                return true;
            }
        }
        return false;
    }

    /** Counts direct {@code setInt(NBT, "jrmcTpint", ...)} calls left in the method. */
    private static int countTpWrites(MethodNode mn) {
        int n = 0;
        for (AbstractInsnNode cur = mn.instructions.getFirst(); cur != null; cur = cur.getNext()) {
            if (!(cur instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) cur;
            if (!NBT.equals(m.owner) || !SET_INT_NBT.equals(m.name)
                    || !"(Ljava/lang/String;I)V".equals(m.desc)) {
                continue;
            }
            AbstractInsnNode value = previousReal(cur);
            AbstractInsnNode key = value == null ? null : previousReal(value);
            if (key instanceof LdcInsnNode && TP.equals(((LdcInsnNode) key).cst)) {
                n++;
            }
        }
        return n;
    }

    /** Converts the three server->client stat pushes to the 64-bit payload. */
    private void patchSyncSites(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/JRMCorePacHanS";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        int total = 0;
        for (String method : new String[] {"handleUpgrade", "handleChar", "handleTick"}) {
            MethodNode mn = null;
            for (MethodNode candidate : cn.methods) {
                if (candidate.name.equals(method)) {
                    mn = candidate;
                    break;
                }
            }
            if (mn == null) {
                fail("JRMCorePacHanS." + method + " not found");
                continue;
            }
            MethodInsnNode stats = null;
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (n instanceof MethodInsnNode) {
                    MethodInsnNode m = (MethodInsnNode) n;
                    if ("JinRyuu/JRMCore/JRMCoreH".equals(m.owner) && "Stats2".equals(m.name)) {
                        stats = m;
                        break;
                    }
                }
            }
            if (stats == null) {
                fail("JRMCorePacHanS." + method + ": Stats2 call not found");
                continue;
            }
            stats.owner = ACCESS;
            stats.name = "Stats2Compat";
            stats.setOpcode(INVOKESTATIC);
            stats.itf = false;
            log.add("  sync: " + method + " now pushes the 64-bit balance");
            total++;
        }
        if (total > 0) {
            mark(name);
        }
    }

    /**
     * Pushes the 64-bit balance once, at the single exit a skill packet falls through to.
     *
     * <p>{@code handleStats3} writes the new balance through the legacy int shim and never calls
     * {@code Stats2}, so the client's stat sheet keeps showing the pre-purchase value until the
     * next periodic resync. Both the learn branch and the level-up branch funnel into the last
     * {@code RETURN} (the earlier returns refuse the packet before any spend), so one push there
     * covers both and fires on the same tick as the purchase.
     */
    private void patchSkillLearnSync(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/JRMCorePacHanS";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        MethodNode mn = find(cn, "handleStats3", "(BBBL" + PLAYER + ";)V");
        if (mn == null) {
            fail("JRMCorePacHanS.handleStats3 not found for the skill sync");
            return;
        }
        AbstractInsnNode lastWrite = null;
        java.util.List<AbstractInsnNode> returns = new java.util.ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == RETURN) {
                returns.add(n);
            } else if (n instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) n;
                if (ACCESS.equals(m.owner) && "setCompat".equals(m.name)) {
                    lastWrite = n;
                }
            }
        }
        if (lastWrite == null) {
            fail("JRMCorePacHanS.handleStats3: no TP write found to follow with a sync");
            return;
        }
        int afterWrite = 0;
        for (AbstractInsnNode r : returns) {
            if (isAfter(r, lastWrite)) {
                afterWrite++;
            }
        }
        if (afterWrite != 1) {
            fail("JRMCorePacHanS.handleStats3: " + afterWrite
                    + " exits after the last TP write; expected a single shared exit");
            return;
        }
        AbstractInsnNode exit = returns.get(returns.size() - 1);
        InsnList push = new InsnList();
        push.add(new VarInsnNode(ALOAD, 4)); // EntityPlayer parameter
        push.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "syncAfterSkill",
                "(L" + PLAYER + ";)V", false));
        mn.instructions.insertBefore(exit, push);
        mark(name);
        log.add("patched JRMCorePacHanS.handleStats3: single exit pushes the 64-bit balance");
    }

    /** True when {@code node} appears later than {@code anchor} in the instruction list. */
    private static boolean isAfter(AbstractInsnNode node, AbstractInsnNode anchor) {
        for (AbstractInsnNode n = anchor.getNext(); n != null; n = n.getNext()) {
            if (n == node) {
                return true;
            }
        }
        return false;
    }

    /**
     * TP spends outside the skill packet, with the local that holds the {@code EntityPlayer}.
     *
     * <p>Techniques ({@code handleTech}), {@code handleQuad}, the racial skill command and the
     * {@code ComJrmc} TP command all debit through the shim and never push, so the sheet kept the
     * pre-spend value. These methods have many exits, so each write site is followed by its own
     * push instead of one at a shared exit.
     */
    public static final String[][] SPEND_SYNC_SITES = {
        {"JinRyuu/JRMCore/JRMCorePacHanS", "handleTech", "tech", "3"},
        {"JinRyuu/JRMCore/JRMCorePacHanS", "handleQuad", "quad", "5"},
        {"JinRyuu/JRMCore/ComJrmcRacialSkill", "func_71515_b", "racial", "5"},
        {"JinRyuu/JRMCore/ComJrmc", "func_71515_b", "cmd", "11"}
    };

    private void patchSpendSyncs(Map<String, byte[]> entries) {
        for (String[] site : SPEND_SYNC_SITES) {
            String className = site[0];
            String methodName = site[1];
            String label = site[2];
            int slot = Integer.parseInt(site[3]);
            ClassNode cn = nodes.get(className);
            if (cn == null) {
                fail("missing class for the " + label + " spend sync: " + className);
                continue;
            }
            MethodNode mn = null;
            int matches = 0;
            for (MethodNode candidate : cn.methods) {
                if (candidate.name.equals(methodName)) {
                    mn = candidate;
                    matches++;
                }
            }
            if (mn == null || matches != 1) {
                fail(className + "." + methodName + ": expected exactly one method, got " + matches);
                continue;
            }
            if (!isPlayerLocal(mn, slot)) {
                int loads = 0;
                for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                    if (n.getOpcode() == ALOAD && ((VarInsnNode) n).var == slot) {
                        loads++;
                    }
                }
                fail(className + "." + methodName + ": local " + slot + " is not the EntityPlayer ("
                        + loads + " aload(s), desc " + mn.desc + ", " + mn.instructions.size()
                        + " insns, lvt "
                        + (mn.localVariables == null ? "none" : mn.localVariables.size() + " entries")
                        + ", maxLocals " + mn.maxLocals + ", methods " + cn.methods.size() + ")");
                continue;
            }
            int writes = 0;
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!isTpWrite(n)) {
                    continue;
                }
                InsnList push = new InsnList();
                push.add(new VarInsnNode(ALOAD, slot));
                push.add(new LdcInsnNode(label));
                push.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "syncAfterSpend",
                        "(L" + PLAYER + ";Ljava/lang/String;)V", false));
                mn.instructions.insert(n, push);
                writes++;
            }
            if (writes == 0) {
                fail(className + "." + methodName + ": no TP write found for the " + label + " sync");
                continue;
            }
            mark(className);
            log.add("patched " + className + "." + methodName + ": " + writes
                    + " TP write(s) push the balance (" + label + ")");
        }
    }

    /** Counts the TP writes ({@code setCompat}/{@code setCompatP} on {@code jrmcTpint}). */
    public static int tpWrites(MethodNode mn) {
        int n = 0;
        for (AbstractInsnNode cur = mn.instructions.getFirst(); cur != null; cur = cur.getNext()) {
            if (isTpWrite(cur)) {
                n++;
            }
        }
        return n;
    }

    /** True when the node is a shim write whose key is the TP key. */
    static boolean isTpWrite(AbstractInsnNode node) {
        if (!(node instanceof MethodInsnNode)) {
            return false;
        }
        MethodInsnNode m = (MethodInsnNode) node;
        if (!ACCESS.equals(m.owner)) {
            return false;
        }
        if ("setCompatP".equals(m.name)) {
            // (int value, EntityPlayer player, String key): the key is the last argument.
            AbstractInsnNode key = previousReal(node);
            return key instanceof LdcInsnNode && TP.equals(((LdcInsnNode) key).cst);
        }
        if ("setCompat".equals(m.name)) {
            // (NBTTagCompound tag, String key, int value): walk back over the value expression.
            AbstractInsnNode cur = previousReal(node);
            for (int i = 0; i < 6 && cur != null; i++, cur = previousReal(cur)) {
                if (cur instanceof LdcInsnNode) {
                    return TP.equals(((LdcInsnNode) cur).cst);
                }
                if (cur instanceof MethodInsnNode && ACCESS.equals(((MethodInsnNode) cur).owner)) {
                    return false;
                }
            }
        }
        return false;
    }

    /** True when {@code slot} holds the {@code EntityPlayer} used by this method's shim calls. */
    private static boolean isPlayerLocal(MethodNode mn, int slot) {
        if (mn.localVariables != null) {
            for (LocalVariableNode lv : mn.localVariables) {
                if (lv.index == slot && lv.desc.startsWith("L" + PLAYER)) {
                    return true;
                }
            }
        }
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if (!ACCESS.equals(m.owner) || !"setCompatP".equals(m.name)) {
                continue;
            }
            AbstractInsnNode arg = previousReal(previousReal(n)); // (value, player, key)
            if (arg instanceof VarInsnNode && arg.getOpcode() == ALOAD
                    && ((VarInsnNode) arg).var == slot) {
                return true;
            }
        }
        // Fallback for classes without a local variable table: the slot is passed as the first
        // argument of a call that takes an EntityPlayer (e.g. JRMCoreH.PlyrAttrbts(player)).
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() != ALOAD || ((VarInsnNode) n).var != slot) {
                continue;
            }
            AbstractInsnNode next = nextReal(n);
            if (next instanceof MethodInsnNode
                    && ((MethodInsnNode) next).desc.startsWith("(L" + PLAYER + ";")) {
                return true;
            }
        }
        return false;
    }

    /** Injects a one-shot syncClient call into handleTick for flagged players. */
    private void patchHandleTickSync(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/JRMCorePacHanS";
        ClassNode cn = nodes.get(name);
        if (cn == null) {
            return;
        }
        MethodNode mn = null;
        for (MethodNode candidate : cn.methods) {
            if (candidate.name.equals("handleTick")) {
                mn = candidate;
                break;
            }
        }
        if (mn == null) {
            fail("JRMCorePacHanS.handleTick not found");
            return;
        }
        InsnList toInsert = new InsnList();
        toInsert.add(new VarInsnNode(ALOAD, 3));   // EntityPlayerMP param
        toInsert.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "syncClientIfNeeded",
                "(Lnet/minecraft/entity/player/EntityPlayer;)V", false));
        toInsert.add(new VarInsnNode(ALOAD, 3));
        toInsert.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "probeAttrUpgrade",
                "(Lnet/minecraft/entity/player/EntityPlayer;)V", false));
        mn.instructions.insertBefore(mn.instructions.getFirst(), toInsert);
        mark(name);
        log.add("patched JRMCorePacHanS.handleTick: deferred login sync");
    }

    /** Pushes the 64-bit TP to the client on login so the HUD is not stuck at zero. */
    private void patchLoginSync(Map<String, byte[]> entries) {
        String name = "JinRyuu/JRMCore/JRMCoreEH";
        byte[] original = entries.get(name + ".class");
        if (original == null) {
            return;
        }
        originalBytes.put(name, original);
        ClassNode cn = readClass(entries, name);
        if (cn == null) {
            return;
        }
        MethodNode mn = find(cn, "UJqX2K",
                "(Lcpw/mods/fml/common/gameevent/PlayerEvent$PlayerLoggedInEvent;)V");
        if (mn == null) {
            fail("JRMCoreEH.UJqX2K not found");
            return;
        }
        MethodInsnNode sendTo = null;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) n;
                if ("sendTo".equals(m.name) && "JinRyuu/JRMCore/p/PD".equals(m.owner)) {
                    sendTo = m;
                    break;
                }
            }
        }
        if (sendTo == null) {
            fail("JRMCoreEH.UJqX2K: PD.sendTo not found");
            return;
        }
        InsnList toInsert = new InsnList();
        toInsert.add(new VarInsnNode(ALOAD, 1));
        toInsert.add(new FieldInsnNode(GETFIELD,
                "cpw/mods/fml/common/gameevent/PlayerEvent$PlayerLoggedInEvent",
                "player", "Lnet/minecraft/entity/player/EntityPlayer;"));
        toInsert.add(new TypeInsnNode(CHECKCAST, "net/minecraft/entity/player/EntityPlayerMP"));
        toInsert.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "flagForSync",
                "(Lnet/minecraft/entity/player/EntityPlayer;)V", false));
        // Diagnostic: -Dbigtp.probe=1 replays the +1000 learn packet on login (HUD/packet test).
        toInsert.add(new VarInsnNode(ALOAD, 1));
        toInsert.add(new FieldInsnNode(GETFIELD,
                "cpw/mods/fml/common/gameevent/PlayerEvent$PlayerLoggedInEvent",
                "player", "Lnet/minecraft/entity/player/EntityPlayer;"));
        toInsert.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "probeSkillLearn",
                "(Lnet/minecraft/entity/player/EntityPlayer;)V", false));
        mn.instructions.insert(sendTo, toInsert);
        entries.put(name + ".class", writeClass(name, cn));
        log.add("patched JRMCoreEH: login pushes the 64-bit TP to the client");
    }

    /**
     * Makes the attribute-upgrade "x1000" button work with the 64-bit balance.
     *
     * <p>{@code JRMCoreH.attrCst(int[], int)} totals the cost in an {@code int} and returns 0 as
     * soon as the sum overflows or exceeds {@code getMaxTP()}. For 1000 points that always
     * happens, so {@code handleUpgrade} hit its {@code cost <= 0} guard and did nothing. The
     * guard and the charge are replaced with {@code TpAccess.affordUpgrade(long, EntityPlayer)}
     * and {@code TpAccess.spendAttrUpgrade(EntityPlayer, int[], int)}, which price the upgrade in
     * {@code long} against the authoritative balance.
     */
    private void patchAttributeUpgrade(Map<String, byte[]> entries) {
        ClassNode pac = nodes.get("JinRyuu/JRMCore/JRMCorePacHanS");
        if (pac == null) {
            fail("attribute patch: JRMCorePacHanS not loaded");
            return;
        }
        MethodNode mn = find(pac, "handleUpgrade", "(BL" + PLAYER + ";)V");
        if (mn == null) {
            fail("attribute patch: handleUpgrade not found");
            return;
        }
        MethodInsnNode attrCall = null;
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n instanceof MethodInsnNode) {
                MethodInsnNode m = (MethodInsnNode) n;
                if ("JinRyuu/JRMCore/JRMCoreH".equals(m.owner) && "attrCst".equals(m.name)
                        && "([II)I".equals(m.desc)) {
                    attrCall = m;
                    break;
                }
            }
        }
        if (attrCall == null) {
            fail("attribute patch: attrCst([II) call not found");
            return;
        }
        // Charge site: pres.setCompat("jrmcTpint", pres.getInteger("jrmcTpint") - cost17).
        int charged = replaceSequence(mn, new String[] {
            "ALOAD 3", "LDC " + TP, "ALOAD 3", "LDC " + TP,
            "INVOKEVIRTUAL " + NBT + "." + GET_INT_NBT + "(Ljava/lang/String;)I",
            "ILOAD 17", "ISUB",
            "INVOKESTATIC " + ACCESS + ".setCompat(L" + NBT + ";Ljava/lang/String;I)V"
        }, AsmSpec.emit(
            "ALOAD 2", "ALOAD 6", "ILOAD 16",
            "INVOKESTATIC " + ACCESS + ".spendAttrUpgrade(L" + PLAYER + ";[II)V"
        ));
        if (charged != 1) {
            fail("attribute patch: charge site not found (" + charged + ")");
            return;
        }
        // Guard: ISTORE 17 / ILOAD 17 / IFLE / read jrmcTpint / ILOAD 17 / IF_ICMPLT.
        List<AbstractInsnNode> seq = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode n = attrCall.getNext(); n != null && seq.size() < 8; n = n.getNext()) {
            if (!AsmSpec.isTransparent(n)) {
                seq.add(n);
            }
        }
        if (seq.size() < 8
                || !(seq.get(2) instanceof JumpInsnNode) || seq.get(2).getOpcode() != IFLE
                || !(seq.get(7) instanceof JumpInsnNode) || seq.get(7).getOpcode() != IF_ICMPLT
                || !(seq.get(0) instanceof VarInsnNode) || seq.get(0).getOpcode() != ISTORE
                || ((VarInsnNode) seq.get(0)).var != 17) {
            fail("attribute patch: unexpected guard shape");
            return;
        }
        LabelNode failLabel = ((JumpInsnNode) seq.get(7)).label;
        if (((JumpInsnNode) seq.get(2)).label != failLabel) {
            fail("attribute patch: guard branches diverge");
            return;
        }
        // ALOAD 6 / ILOAD 16 stay, so any stack map frame around them keeps its shape.
        MethodInsnNode costCall = new MethodInsnNode(INVOKESTATIC, ACCESS, "attrCstLong",
                "([II)J", false);
        mn.instructions.set(attrCall, costCall);
        for (AbstractInsnNode n : seq) {
            mn.instructions.remove(n);
        }
        InsnList repl = new InsnList();
        repl.add(new VarInsnNode(ALOAD, 2));
        repl.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "affordUpgrade",
                "(JL" + PLAYER + ";)Z", false));
        repl.add(new JumpInsnNode(IFEQ, failLabel));
        mn.instructions.insert(costCall, repl);
        // GUI and any other caller see a saturated value instead of 0.
        ClassNode h = nodes.get("JinRyuu/JRMCore/JRMCoreH");
        MethodNode cost = h == null ? null : find(h, "attrCst", "([II)I");
        if (cost == null) {
            fail("attribute patch: JRMCoreH.attrCst([II) not found");
            return;
        }
        cost.instructions.clear();
        if (cost.tryCatchBlocks != null) {
            cost.tryCatchBlocks.clear();
        }
        if (cost.localVariables != null) {
            cost.localVariables.clear();
        }
        cost.instructions.add(new VarInsnNode(ALOAD, 0));
        cost.instructions.add(new VarInsnNode(ILOAD, 1));
        cost.instructions.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "attrCstLong",
                "([II)J", false));
        cost.instructions.add(new MethodInsnNode(INVOKESTATIC, ACCESS, "mirror", "(J)I", false));
        cost.instructions.add(new InsnNode(IRETURN));
        cost.maxStack = 4;
        mark(h.name);
        mark(pac.name);
        log.add("handleUpgrade: attribute cost is 64-bit, x1000 included");
    }

    /** Redirects every remaining legacy write in the TP methods through the delta shim. */
    private void substituteLegacyWrites(Map<String, byte[]> entries) {
        int nbtSwaps = 0;
        int playerSwaps = 0;
        for (String spec : TP_METHODS) {
            int hash = spec.indexOf('#');
            String className = spec.substring(0, hash);
            String methodName = spec.substring(hash + 1);
            ClassNode cn = nodes.get(className);
            if (cn == null) {
                fail("missing class for legacy-write pass: " + className);
                continue;
            }
            boolean touched = false;
            for (MethodNode mn : cn.methods) {
                if (!mn.name.equals(methodName)) {
                    continue;
                }
                for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                    if (!(n instanceof MethodInsnNode)) {
                        continue;
                    }
                    MethodInsnNode m = (MethodInsnNode) n;
                    if (NBT.equals(m.owner) && SET_INT_NBT.equals(m.name)
                            && "(Ljava/lang/String;I)V".equals(m.desc)) {
                        m.name = "setCompat";
                        m.desc = "(L" + NBT + ";Ljava/lang/String;I)V";
                        m.owner = ACCESS;
                        m.setOpcode(INVOKESTATIC);
                        m.itf = false;
                        nbtSwaps++;
                        touched = true;
                    } else if ("JinRyuu/JRMCore/JRMCoreH".equals(m.owner)
                            && "setInt".equals(m.name)
                            && ("(IL" + PLAYER + ";Ljava/lang/String;)V").equals(m.desc)) {
                        m.name = "setCompatP";
                        m.desc = "(IL" + PLAYER + ";Ljava/lang/String;)V";
                        m.owner = ACCESS;
                        m.setOpcode(INVOKESTATIC);
                        m.itf = false;
                        playerSwaps++;
                        touched = true;
                    }
                }
            }
            if (touched) {
                mark(cn.name);
            }
        }
        log.add("legacy write shim: " + nbtSwaps + " NBTTagCompound writes, "
                + playerSwaps + " JRMCoreH.setInt writes");
    }

    // ------------------------------------------------------------------ helpers

    private static AbstractInsnNode previousReal(AbstractInsnNode from) {
        AbstractInsnNode n = from.getPrevious();
        while (n != null && AsmSpec.isTransparent(n)) {
            n = n.getPrevious();
        }
        return n;
    }

    private static AbstractInsnNode nextReal(AbstractInsnNode from) {
        AbstractInsnNode n = from.getNext();
        while (n != null && AsmSpec.isTransparent(n)) {
            n = n.getNext();
        }
        return n;
    }

    /** Replaces the first occurrence of {@code before}; returns the number of replacements. */
    private static int replaceSequence(MethodNode mn, String[] before, AbstractInsnNode[] after) {
        return replaceSequenceAll(mn, before, after, 1);
    }

    /**
     * Replaces up to {@code limit} occurrences of {@code before}.
     *
     * <p>Matching skips labels, line numbers and frames, but those nodes are left in place so
     * that branch targets stay valid.
     */
    private static int replaceSequenceAll(MethodNode mn, String[] before, AbstractInsnNode[] after,
            int limit) {
        int replaced = 0;
        InsnList il = mn.instructions;
        for (int guard = 0; guard < 4096 && replaced < limit; guard++) {
            List<AbstractInsnNode> match = matchAt(il, before);
            if (match == null) {
                break;
            }
            AbstractInsnNode first = match.get(0);
            for (AbstractInsnNode node : after) {
                il.insertBefore(first, node);
            }
            for (AbstractInsnNode node : match) {
                il.remove(node);
            }
            replaced++;
        }
        return replaced;
    }

    private static List<AbstractInsnNode> matchAt(InsnList il, String[] before) {
        AbstractInsnNode cursor = il.getFirst();
        while (cursor != null) {
            if (AsmSpec.isTransparent(cursor)) {
                cursor = cursor.getNext();
                continue;
            }
            List<AbstractInsnNode> match = new ArrayList<AbstractInsnNode>();
            AbstractInsnNode probe = cursor;
            boolean ok = true;
            for (String expected : before) {
                while (probe != null && AsmSpec.isTransparent(probe)) {
                    probe = probe.getNext();
                }
                if (probe == null) {
                    ok = false;
                    break;
                }
                String sig;
                try {
                    sig = AsmSpec.signature(probe);
                } catch (RuntimeException ex) {
                    ok = false;
                    break;
                }
                if (!sig.equals(expected)) {
                    ok = false;
                    break;
                }
                match.add(probe);
                probe = probe.getNext();
            }
            if (ok) {
                return match;
            }
            cursor = cursor.getNext();
        }
        return null;
    }

    private static boolean replaceGetterAndCall(MethodNode mn, String owner, String oldField,
            String oldDesc, String newField, String newDesc, String callOwner, String oldName,
            String oldCallDesc, String newName, String newCallDesc) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if (!callOwner.equals(m.owner) || !oldName.equals(m.name) || !oldCallDesc.equals(m.desc)) {
                continue;
            }
            AbstractInsnNode prev = previousReal(n);
            if (prev instanceof FieldInsnNode) {
                FieldInsnNode f = (FieldInsnNode) prev;
                if (owner.equals(f.owner) && oldField.equals(f.name) && oldDesc.equals(f.desc)) {
                    f.name = newField;
                    f.desc = newDesc;
                    m.name = newName;
                    m.desc = newCallDesc;
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean replaceCallAndSetter(MethodNode mn, String owner, String oldCall,
            String oldCallDesc, String expectedText, String oldField, String oldFieldDesc,
            String newCall, String newCallDesc, String newText, String newField,
            String newFieldDesc) {
        for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode m = (MethodInsnNode) n;
            if (!oldCall.equals(m.name) || !oldCallDesc.equals(m.desc)) {
                continue;
            }
            AbstractInsnNode next = n.getNext();
            while (next != null && AsmSpec.isTransparent(next)) {
                next = next.getNext();
            }
            if (next instanceof FieldInsnNode) {
                FieldInsnNode f = (FieldInsnNode) next;
                if (owner.equals(f.owner) && oldField.equals(f.name)
                        && oldFieldDesc.equals(f.desc) && f.getOpcode() == PUTFIELD) {
                    m.name = newCall;
                    m.desc = newCallDesc;
                    f.name = newField;
                    f.desc = newFieldDesc;
                    return true;
                }
            }
        }
        return false;
    }

    private static MethodNode find(ClassNode cn, String name, String desc) {
        for (MethodNode mn : cn.methods) {
            if (mn.name.equals(name) && mn.desc.equals(desc)) {
                return mn;
            }
        }
        return null;
    }

    private static ClassNode readClass(Map<String, byte[]> entries, String internalName) {
        byte[] bytes = entries.get(internalName + ".class");
        if (bytes == null) {
            return null;
        }
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, 0);
        return cn;
    }

    /**
     * Re-emits a class seeded with the original constant pool.
     *
     * <p>Seeding the writer with the original {@link ClassReader} keeps the emitted class
     * structurally faithful to the input, which matters for the large obfuscated classes in
     * JRMCore.
     */
    // ------------------------------------------------------------ NPCDBC target

    /**
     * NPCDBC mirrors the player's TP into its own {@code DBCData.TP} int field.
     *
     * <p>Only the write back to the player compound needs to change: routing it through the
     * delta shim keeps the 64-bit authority intact while NPCDBC keeps operating on its 32-bit
     * cached mirror. Reading needs no change because the mirror is always written consistently.
     */
    private void patchNpcdbc(Map<String, byte[]> entries) {
        String name = "kamkeel/npcdbc/data/dbcdata/DBCData";
        byte[] original = entries.get(name + ".class");
        if (original == null) {
            fail("NPCDBC class missing: " + name);
            return;
        }
        ClassNode cn = new ClassNode();
        new ClassReader(original).accept(cn, 0);

        int swaps = 0;
        for (MethodNode mn : cn.methods) {
            if (!"saveFromNBT".equals(mn.name)) {
                continue;
            }
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!(n instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode m = (MethodInsnNode) n;
                if (!NBT.equals(m.owner) || !SET_INT_NBT.equals(m.name)
                        || !"(Ljava/lang/String;I)V".equals(m.desc)) {
                    continue;
                }
                if (!isTpWrite(m, name)) {
                    continue;
                }
                m.owner = ACCESS;
                m.name = "setCompat";
                m.desc = "(L" + NBT + ";Ljava/lang/String;I)V";
                m.setOpcode(INVOKESTATIC);
                m.itf = false;
                swaps++;
            }
        }
        if (swaps != 1) {
            fail("NPCDBC DBCData.saveFromNBT: expected one TP write, got " + swaps);
            return;
        }
        ClassWriter cw = new ClassWriter(new ClassReader(original), ClassWriter.COMPUTE_MAXS);
        cn.accept(cw);
        entries.put(name + ".class", cw.toByteArray());
        log.add("patched NPCDBC DBCData: TP write-back keeps the 64-bit authority");

        retargetDisplayClasses(entries, new String[] {NPC_DISPLAY});
    }

    // ------------------------------------------------------------- HUD display

    /** Switches the printed balance in the given classes from the int mirror to the long field. */
    private void retargetDisplayClasses(Map<String, byte[]> entries, String[] names) {
        for (String name : names) {
            byte[] original = entries.get(name + ".class");
            if (original == null) {
                fail("display class missing: " + name);
                continue;
            }
            ClassNode cn = new ClassNode();
            new ClassReader(original).accept(cn, 0);
            int sites = retargetDisplayReads(cn);
            int costSites = retargetCostReads(cn);
            if (sites == 0) {
                fail("display class has no formattable TP read: " + name);
                continue;
            }
            ClassWriter cw = new ClassWriter(new ClassReader(original), ClassWriter.COMPUTE_MAXS);
            cn.accept(cw);
            entries.put(name + ".class", cw.toByteArray());
            log.add("display read -> curTPLong: " + name + " (" + sites + " site(s))");
            if (costSites > 0) {
                log.add("display cost -> 64-bit: " + name + " (" + costSites + " site(s))");
            }
        }
    }

    /**
     * Rewrites every printed TP value to read the 64-bit field.
     *
     * <p>Each draw site has the same shape:
     * {@code GETSTATIC JRMCoreH.curTP:I; I2L; INVOKESTATIC JRMCoreH.numSep:(J)Ljava/lang/String;}
     * Pointing the read at {@code curTPLong:J} and dropping the widening leaves the stack type at
     * the formatting call unchanged (long before, long after), so the existing stack map frames
     * stay valid and no frame recomputation is needed.
     *
     * <p>Comparison sites are deliberately left on the int mirror: the mirror is saturated at
     * {@code Integer.MAX_VALUE}, so {@code >= cost} and the "below 100" warning keep their
     * original meaning.
     */
    private int retargetDisplayReads(ClassNode cn) {
        int sites = 0;
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null || mn.instructions.size() == 0) {
                continue;
            }
            // Collect first, mutate afterwards: removing a node while walking the list would
            // invalidate the cursor.
            List<AbstractInsnNode[]> pairs = new ArrayList<AbstractInsnNode[]>();
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!isLegacyTpRead(n)) {
                    continue;
                }
                AbstractInsnNode widen = nextRealBeforeFrame(n);
                if (widen == null || widen.getOpcode() != I2L) {
                    continue;
                }
                AbstractInsnNode call = nextRealBeforeFrame(widen);
                if (!(call instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode m = (MethodInsnNode) call;
                if (!"JinRyuu/JRMCore/JRMCoreH".equals(m.owner) || !"numSep".equals(m.name)) {
                    continue;
                }
                pairs.add(new AbstractInsnNode[] {n, widen});
            }
            for (AbstractInsnNode[] pair : pairs) {
                FieldInsnNode read = (FieldInsnNode) pair[0];
                read.name = "curTPLong";
                read.desc = "J";
                mn.instructions.remove(pair[1]);
                sites++;
            }
        }
        return sites;
    }

    /**
     * Switches the printed attribute-upgrade cost from the saturated int to the exact 64-bit value.
     *
     * <p>Two shapes exist and both print the number to the player:
     *
     * <ul>
     *   <li>{@code attrCst:([II)I; I2L; numSep:(J)} — the call becomes {@code attrCstLong:([II)J}
     *       and the widening is dropped;</li>
     *   <li>{@code attrCst:([II)I; StringBuilder.append:(I)} — the call becomes
     *       {@code attrCstLong:([II)J} and the append descriptor becomes {@code (J)}.</li>
     * </ul>
     *
     * <p>In both cases the stack type at the formatting call is {@code long} before and after, so
     * no stack map frame changes. Sites that store the cost in an {@code int} (button state and the
     * affordability comparison) are left alone on purpose: they compare against the int mirror and
     * cannot carry 64 bits.
     */
    private int retargetCostReads(ClassNode cn) {
        int sites = 0;
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null || mn.instructions.size() == 0) {
                continue;
            }
            List<AbstractInsnNode[]> pairs = new ArrayList<AbstractInsnNode[]>();
            for (AbstractInsnNode n = mn.instructions.getFirst(); n != null; n = n.getNext()) {
                if (!(n instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode m = (MethodInsnNode) n;
                if (!"JinRyuu/JRMCore/JRMCoreH".equals(m.owner) || !"attrCst".equals(m.name)
                        || !"([II)I".equals(m.desc)) {
                    continue;
                }
                AbstractInsnNode next = nextRealBeforeFrame(n);
                if (next == null) {
                    continue;
                }
                if (next.getOpcode() == I2L) {
                    AbstractInsnNode call = nextRealBeforeFrame(next);
                    if (!(call instanceof MethodInsnNode)) {
                        continue;
                    }
                    MethodInsnNode fmt = (MethodInsnNode) call;
                    if (!"JinRyuu/JRMCore/JRMCoreH".equals(fmt.owner) || !"numSep".equals(fmt.name)) {
                        continue;
                    }
                    pairs.add(new AbstractInsnNode[] {n, next, fmt});
                } else if (next instanceof MethodInsnNode) {
                    MethodInsnNode fmt = (MethodInsnNode) next;
                    if (!"java/lang/StringBuilder".equals(fmt.owner) || !"append".equals(fmt.name)
                            || !"(I)Ljava/lang/StringBuilder;".equals(fmt.desc)) {
                        continue;
                    }
                    pairs.add(new AbstractInsnNode[] {n, null, fmt});
                }
            }
            for (AbstractInsnNode[] pair : pairs) {
                MethodInsnNode cost = (MethodInsnNode) pair[0];
                cost.owner = ACCESS;
                cost.name = "attrCstLong";
                cost.desc = "([II)J";
                if (pair[1] != null) {
                    mn.instructions.remove(pair[1]);
                } else {
                    ((MethodInsnNode) pair[2]).desc = "(J)Ljava/lang/StringBuilder;";
                }
                sites++;
            }
        }
        return sites;
    }

    /**
     * Next instruction that carries an opcode, skipping labels and line numbers.
     *
     * <p>Returns {@code null} when a stack map frame sits in between: such a frame pins the stack
     * type at that point, so rewriting the read across it would leave the frame inconsistent.
     * Callers must treat {@code null} as "do not rewrite this site".
     */
    private static AbstractInsnNode nextRealBeforeFrame(AbstractInsnNode from) {
        AbstractInsnNode n = from.getNext();
        while (n != null) {
            if (n instanceof org.objectweb.asm.tree.FrameNode) {
                return null;
            }
            if (n.getOpcode() >= 0) {
                return n;
            }
            n = n.getNext();
        }
        return null;
    }

    /** True for {@code GETSTATIC JRMCoreH.curTP:I}, the saturating 32-bit mirror. */
    static boolean isLegacyTpRead(AbstractInsnNode n) {
        if (!(n instanceof FieldInsnNode) || n.getOpcode() != GETSTATIC) {
            return false;
        }
        FieldInsnNode f = (FieldInsnNode) n;
        return "JinRyuu/JRMCore/JRMCoreH".equals(f.owner) && "curTP".equals(f.name)
                && "I".equals(f.desc);
    }

    /** True when any class in the jar calls into the BigTP runtime. */
    static boolean referencesRuntime(Map<String, byte[]> entries) {
        byte[] needle = ACCESS.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (!e.getKey().endsWith(".class")) {
                continue;
            }
            if (indexOf(e.getValue(), needle) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    /** True when the write call is fed by {@code jrmcTpint} from the owner's TP field. */
    private static boolean isTpWrite(MethodInsnNode write, String owner) {
        boolean sawKey = false;
        boolean sawField = false;
        AbstractInsnNode n = write;
        for (int i = 0; i < 6 && n != null; i++) {
            n = previousReal(n);
            if (n instanceof LdcInsnNode && TP.equals(((LdcInsnNode) n).cst)) {
                sawKey = true;
            }
            if (n instanceof FieldInsnNode) {
                FieldInsnNode f = (FieldInsnNode) n;
                if (owner.equals(f.owner) && "TP".equals(f.name) && f.getOpcode() == GETFIELD) {
                    sawField = true;
                }
            }
        }
        return sawKey && sawField;
    }

    private byte[] writeClass(String internalName, ClassNode cn) {
        ClassReader reader = new ClassReader(originalBytes.get(internalName));
        ClassWriter cw = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        cn.accept(cw);
        return cw.toByteArray();
    }

    /** Reads {@code *.class} files from a directory tree, keyed by JAR entry name. */
    static Map<String, byte[]> readRuntime(File dir) throws Exception {
        if (!dir.isDirectory()) {
            throw new IllegalArgumentException("runtime classes directory not found: " + dir);
        }
        Map<String, byte[]> entries = new LinkedHashMap<String, byte[]>();
        Path root = dir.toPath();
        java.util.List<Path> files = new ArrayList<Path>();
        try (java.util.stream.Stream<Path> walk = Files.walk(root)) {
            walk.filter(p -> p.toString().endsWith(".class")).forEach(files::add);
        }
        java.util.Collections.sort(files);
        for (Path p : files) {
            String name = root.relativize(p).toString().replace(File.separatorChar, '/');
            entries.put(name, Files.readAllBytes(p));
        }
        return entries;
    }

    static Map<String, byte[]> read(File file) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<String, byte[]>();
        try (ZipFile zip = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> it = zip.entries();
            while (it.hasMoreElements()) {
                ZipEntry entry = it.nextElement();
                if (entry.isDirectory()) {
                    // Kept as an empty entry so the rebuild preserves the archive layout.
                    entries.put(entry.getName(), new byte[0]);
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    entries.put(entry.getName(), readAll(in));
                }
            }
        }
        return entries;
    }

    private static void write(File out, Map<String, byte[]> entries) throws Exception {
        Files.createDirectories(out.toPath().toAbsolutePath().getParent());
        Map<String, byte[]> sorted = new TreeMap<String, byte[]>(entries);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(out))) {
            zip.setLevel(9);
            long time = 946684800000L; // fixed timestamp keeps builds reproducible
            for (Map.Entry<String, byte[]> e : sorted.entrySet()) {
                ZipEntry entry = new ZipEntry(e.getKey());
                entry.setTime(time);
                if (e.getKey().endsWith("/")) {
                    entry.setSize(0);
                }
                zip.putNextEntry(entry);
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream(65536);
        byte[] chunk = new byte[65536];
        int n;
        while ((n = in.read(chunk)) > 0) {
            buf.write(chunk, 0, n);
        }
        return buf.toByteArray();
    }

    static String sha256(Path path) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] data = Files.readAllBytes(path);
        byte[] digest = md.digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }

    private void fail(String message) {
        failures.add(message);
    }

    private int dump() {
        for (String line : log) {
            System.out.println("[patcher] " + line);
        }
        for (String line : failures) {
            System.out.println("[FAIL] " + line);
        }
        System.out.println("[patcher] result: " + (failures.isEmpty() ? "OK" : "FAILED"));
        return failures.isEmpty() ? 0 : 1;
    }
}
