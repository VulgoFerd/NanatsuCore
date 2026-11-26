package bigtp.scan;

/** Minimal opcode mnemonic table for readable scanner output. */
final class OpcodeNames {

    private static final String[] NAMES = new String[256];

    static {
        String[][] table = {
            {"NOP", "ACONST_NULL", "ICONST_M1", "ICONST_0", "ICONST_1", "ICONST_2", "ICONST_3",
             "ICONST_4", "ICONST_5", "LCONST_0", "LCONST_1", "FCONST_0", "FCONST_1", "FCONST_2",
             "DCONST_0", "DCONST_1"},
            {"BIPUSH", "SIPUSH", "LDC"},
            {}
        };
        for (int i = 0; i < 16; i++) {
            NAMES[i] = table[0][i];
        }
        NAMES[16] = "BIPUSH";
        NAMES[17] = "SIPUSH";
        NAMES[18] = "LDC";

        String[] loads = {"ILOAD", "LLOAD", "FLOAD", "DLOAD", "ALOAD"};
        for (int i = 0; i < loads.length; i++) {
            NAMES[21 + i] = loads[i];
            for (int k = 0; k < 4; k++) {
                NAMES[26 + i * 4 + k] = loads[i] + "_" + k;
            }
        }
        String[] arrays = {"IALOAD", "LALOAD", "FALOAD", "DALOAD", "AALOAD", "BALOAD", "CALOAD", "SALOAD"};
        for (int i = 0; i < arrays.length; i++) {
            NAMES[46 + i] = arrays[i];
        }
        String[] stores = {"ISTORE", "LSTORE", "FSTORE", "DSTORE", "ASTORE"};
        for (int i = 0; i < stores.length; i++) {
            NAMES[54 + i] = stores[i];
            for (int k = 0; k < 4; k++) {
                NAMES[59 + i * 4 + k] = stores[i] + "_" + k;
            }
        }
        String[] astores = {"IASTORE", "LASTORE", "FASTORE", "DASTORE", "AASTORE", "BASTORE", "CASTORE", "SASTORE"};
        for (int i = 0; i < astores.length; i++) {
            NAMES[79 + i] = astores[i];
        }
        String[] stack = {"POP", "POP2", "DUP", "DUP_X1", "DUP_X2", "DUP2", "DUP2_X1", "DUP2_X2", "SWAP"};
        for (int i = 0; i < stack.length; i++) {
            NAMES[87 + i] = stack[i];
        }
        String[] math = {"IADD", "LADD", "FADD", "DADD", "ISUB", "LSUB", "FSUB", "DSUB", "IMUL", "LMUL",
                         "FMUL", "DMUL", "IDIV", "LDIV", "FDIV", "DDIV", "IREM", "LREM", "FREM", "DREM",
                         "INEG", "LNEG", "FNEG", "DNEG", "ISHL", "LSHL", "ISHR", "LSHR", "IUSHR", "LUSHR",
                         "IAND", "LAND", "IOR", "LOR", "IXOR", "LXOR"};
        for (int i = 0; i < math.length; i++) {
            NAMES[96 + i] = math[i];
        }
        NAMES[132] = "IINC";
        String[] conv = {"I2L", "I2F", "I2D", "L2I", "L2F", "L2D", "F2I", "F2L", "F2D", "D2I", "D2L", "D2F",
                         "I2B", "I2C", "I2S"};
        for (int i = 0; i < conv.length; i++) {
            NAMES[133 + i] = conv[i];
        }
        String[] cmp = {"LCMP", "FCMPL", "FCMPG", "DCMPL", "DCMPG"};
        for (int i = 0; i < cmp.length; i++) {
            NAMES[148 + i] = cmp[i];
        }
        String[] jumps = {"IFEQ", "IFNE", "IFLT", "IFGE", "IFGT", "IFLE", "IF_ICMPEQ", "IF_ICMPNE",
                          "IF_ICMPLT", "IF_ICMPGE", "IF_ICMPGT", "IF_ICMPLE", "IF_ACMPEQ", "IF_ACMPNE",
                          "GOTO", "JSR"};
        for (int i = 0; i < jumps.length; i++) {
            NAMES[153 + i] = jumps[i];
        }
        NAMES[169] = "RET";
        NAMES[170] = "TABLESWITCH";
        NAMES[171] = "LOOKUPSWITCH";
        String[] rets = {"IRETURN", "LRETURN", "FRETURN", "DRETURN", "ARETURN", "RETURN"};
        for (int i = 0; i < rets.length; i++) {
            NAMES[172 + i] = rets[i];
        }
        NAMES[178] = "GETSTATIC";
        NAMES[179] = "PUTSTATIC";
        NAMES[180] = "GETFIELD";
        NAMES[181] = "PUTFIELD";
        NAMES[182] = "INVOKEVIRTUAL";
        NAMES[183] = "INVOKESPECIAL";
        NAMES[184] = "INVOKESTATIC";
        NAMES[185] = "INVOKEINTERFACE";
        NAMES[186] = "INVOKEDYNAMIC";
        NAMES[187] = "NEW";
        NAMES[188] = "NEWARRAY";
        NAMES[189] = "ANEWARRAY";
        NAMES[190] = "ARRAYLENGTH";
        NAMES[191] = "ATHROW";
        NAMES[192] = "CHECKCAST";
        NAMES[193] = "INSTANCEOF";
        NAMES[194] = "MONITORENTER";
        NAMES[195] = "MONITOREXIT";
        NAMES[197] = "MULTIANEWARRAY";
        NAMES[198] = "IFNULL";
        NAMES[199] = "IFNONNULL";
    }

    private OpcodeNames() {
    }

    static String name(int opcode) {
        if (opcode < 0) {
            return "<label>";
        }
        String n = opcode < NAMES.length ? NAMES[opcode] : null;
        return n != null ? n : ("OP_" + opcode);
    }
}
