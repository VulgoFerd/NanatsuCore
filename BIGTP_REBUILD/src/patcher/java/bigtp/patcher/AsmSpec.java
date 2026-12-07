package bigtp.patcher;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Tiny textual assembler for the patch rules.
 *
 * <p>Rules are written as lists of human-checkable instruction strings. Every rule declares the
 * exact instructions it expects to find, and the exact instructions that replace them, so a
 * mismatch on an unexpected JAR fails loudly instead of corrupting bytecode.
 */
public final class AsmSpec implements Opcodes {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    private AsmSpec() {
    }

    /** True for nodes that carry no execution semantics and are skipped while matching. */
    public static boolean isTransparent(AbstractInsnNode node) {
        return node instanceof LineNumberNode
                || node.getType() == AbstractInsnNode.FRAME
                || node.getType() == AbstractInsnNode.LABEL;
    }

    /** Canonical text of an instruction, used both for matching and for reports. */
    public static String signature(AbstractInsnNode node) {
        if (node instanceof MethodInsnNode) {
            MethodInsnNode m = (MethodInsnNode) node;
            return opcodeName(m.getOpcode()) + " " + m.owner + "." + m.name + m.desc;
        }
        if (node instanceof FieldInsnNode) {
            FieldInsnNode f = (FieldInsnNode) node;
            return opcodeName(f.getOpcode()) + " " + f.owner + "." + f.name + ":" + f.desc;
        }
        if (node instanceof VarInsnNode) {
            VarInsnNode v = (VarInsnNode) node;
            return opcodeName(v.getOpcode()) + " " + v.var;
        }
        if (node instanceof IntInsnNode && node.getOpcode() != LDC) {
            return opcodeName(node.getOpcode()) + " " + ((IntInsnNode) node).operand;
        }
        if (node instanceof TypeInsnNode) {
            TypeInsnNode t = (TypeInsnNode) node;
            return opcodeName(t.getOpcode()) + " " + t.desc;
        }
        if (node instanceof LdcInsnNode) {
            Object c = ((LdcInsnNode) node).cst;
            if (c instanceof String) {
                return "LDC " + c;
            }
            if (c instanceof Long) {
                return "LDC_LONG " + c;
            }
            if (c instanceof Integer) {
                return "LDC_INT " + c;
            }
            return "LDC " + c;
        }
        String name = opcodeName(node.getOpcode());
        if (name != null) {
            return name;
        }
        throw new IllegalArgumentException("unsupported instruction: opcode " + node.getOpcode()
                + " type " + node.getType());
    }

    private static String opcodeName(int opcode) {
        switch (opcode) {
            case NOP: return "NOP";
            case ACONST_NULL: return "ACONST_NULL";
            case ICONST_M1: return "ICONST_M1";
            case ICONST_0: return "ICONST_0";
            case ICONST_1: return "ICONST_1";
            case ICONST_2: return "ICONST_2";
            case ICONST_3: return "ICONST_3";
            case ICONST_4: return "ICONST_4";
            case ICONST_5: return "ICONST_5";
            case LCONST_0: return "LCONST_0";
            case LCONST_1: return "LCONST_1";
            case IALOAD: return "IALOAD";
            case AALOAD: return "AALOAD";
            case IASTORE: return "IASTORE";
            case AASTORE: return "AASTORE";
            case ALOAD: return "ALOAD";
            case ILOAD: return "ILOAD";
            case LLOAD: return "LLOAD";
            case FLOAD: return "FLOAD";
            case DLOAD: return "DLOAD";
            case ASTORE: return "ASTORE";
            case ISTORE: return "ISTORE";
            case LSTORE: return "LSTORE";
            case FSTORE: return "FSTORE";
            case DSTORE: return "DSTORE";
            case BIPUSH: return "BIPUSH";
            case SIPUSH: return "SIPUSH";
            case POP: return "POP";
            case DUP: return "DUP";
            case DUP_X1: return "DUP_X1";
            case SWAP: return "SWAP";
            case IADD: return "IADD";
            case LADD: return "LADD";
            case ISUB: return "ISUB";
            case LSUB: return "LSUB";
            case IMUL: return "IMUL";
            case IDIV: return "IDIV";
            case IREM: return "IREM";
            case INEG: return "INEG";
            case I2L: return "I2L";
            case I2B: return "I2B";
            case I2C: return "I2C";
            case I2S: return "I2S";
            case L2I: return "L2I";
            case LCMP: return "LCMP";
            case IFEQ: return "IFEQ";
            case IFNE: return "IFNE";
            case IFLT: return "IFLT";
            case IFGE: return "IFGE";
            case IFGT: return "IFGT";
            case IFLE: return "IFLE";
            case IF_ICMPEQ: return "IF_ICMPEQ";
            case IF_ICMPNE: return "IF_ICMPNE";
            case IF_ICMPLT: return "IF_ICMPLT";
            case IF_ICMPGE: return "IF_ICMPGE";
            case IF_ICMPGT: return "IF_ICMPGT";
            case IF_ICMPLE: return "IF_ICMPLE";
            case IF_ACMPEQ: return "IF_ACMPEQ";
            case IF_ACMPNE: return "IF_ACMPNE";
            case GOTO: return "GOTO";
            case IRETURN: return "IRETURN";
            case LRETURN: return "LRETURN";
            case FRETURN: return "FRETURN";
            case ARETURN: return "ARETURN";
            case RETURN: return "RETURN";
            case GETSTATIC: return "GETSTATIC";
            case PUTSTATIC: return "PUTSTATIC";
            case GETFIELD: return "GETFIELD";
            case PUTFIELD: return "PUTFIELD";
            case INVOKEVIRTUAL: return "INVOKEVIRTUAL";
            case INVOKESPECIAL: return "INVOKESPECIAL";
            case INVOKESTATIC: return "INVOKESTATIC";
            case INVOKEINTERFACE: return "INVOKEINTERFACE";
            case NEW: return "NEW";
            case NEWARRAY: return "NEWARRAY";
            case ANEWARRAY: return "ANEWARRAY";
            case ARRAYLENGTH: return "ARRAYLENGTH";
            case ATHROW: return "ATHROW";
            case CHECKCAST: return "CHECKCAST";
            case INSTANCEOF: return "INSTANCEOF";
            case MONITORENTER: return "MONITORENTER";
            case MONITOREXIT: return "MONITOREXIT";
            case IFNULL: return "IFNULL";
            case IFNONNULL: return "IFNONNULL";
            case LDC: return "LDC";
            default: return null;
        }
    }

    /** Builds instructions from their textual form. */
    public static AbstractInsnNode[] emit(String... specs) {
        List<AbstractInsnNode> out = new ArrayList<AbstractInsnNode>();
        for (String spec : specs) {
            out.add(one(spec.trim()));
        }
        return out.toArray(new AbstractInsnNode[0]);
    }

    private static AbstractInsnNode one(String spec) {
        int space = spec.indexOf(' ');
        String op = space < 0 ? spec : spec.substring(0, space);
        String arg = space < 0 ? "" : spec.substring(space + 1).trim();

        switch (op) {
            case "ALOAD": return new VarInsnNode(ALOAD, Integer.parseInt(arg));
            case "ILOAD": return new VarInsnNode(ILOAD, Integer.parseInt(arg));
            case "LLOAD": return new VarInsnNode(LLOAD, Integer.parseInt(arg));
            case "ASTORE": return new VarInsnNode(ASTORE, Integer.parseInt(arg));
            case "ISTORE": return new VarInsnNode(ISTORE, Integer.parseInt(arg));
            case "LSTORE": return new VarInsnNode(LSTORE, Integer.parseInt(arg));
            case "I2L": return new org.objectweb.asm.tree.InsnNode(I2L);
            case "L2I": return new org.objectweb.asm.tree.InsnNode(L2I);
            case "DUP": return new org.objectweb.asm.tree.InsnNode(DUP);
            case "POP": return new org.objectweb.asm.tree.InsnNode(POP);
            case "LCONST_0": return new org.objectweb.asm.tree.InsnNode(LCONST_0);
            case "LCONST_1": return new org.objectweb.asm.tree.InsnNode(LCONST_1);
            case "ICONST_0": return new org.objectweb.asm.tree.InsnNode(ICONST_0);
            case "ICONST_1": return new org.objectweb.asm.tree.InsnNode(ICONST_1);
            case "RETURN": return new org.objectweb.asm.tree.InsnNode(RETURN);
            case "NEW": return new TypeInsnNode(NEW, arg);
            case "CHECKCAST": return new TypeInsnNode(CHECKCAST, arg);
            case "LDC": return new LdcInsnNode(arg);
            case "LDC_INT": return new LdcInsnNode(Integer.parseInt(arg));
            case "LDC_LONG": return new LdcInsnNode(Long.parseLong(arg));
            case "GETSTATIC": return field(GETSTATIC, arg);
            case "PUTSTATIC": return field(PUTSTATIC, arg);
            case "GETFIELD": return field(GETFIELD, arg);
            case "PUTFIELD": return field(PUTFIELD, arg);
            case "INVOKESTATIC": return method(INVOKESTATIC, arg);
            case "INVOKEVIRTUAL": return method(INVOKEVIRTUAL, arg);
            case "INVOKESPECIAL": return method(INVOKESPECIAL, arg);
            default:
                throw new IllegalArgumentException("cannot assemble: " + spec);
        }
    }

    private static AbstractInsnNode field(int opcode, String spec) {
        int dot = spec.lastIndexOf('.');
        int colon = spec.lastIndexOf(':');
        return new FieldInsnNode(opcode, spec.substring(0, dot), spec.substring(dot + 1, colon),
                spec.substring(colon + 1));
    }

    private static AbstractInsnNode method(int opcode, String spec) {
        int paren = spec.indexOf('(');
        int dot = spec.lastIndexOf('.', paren);
        return new MethodInsnNode(opcode, spec.substring(0, dot), spec.substring(dot + 1, paren),
                spec.substring(paren), opcode == INVOKEINTERFACE);
    }
}
