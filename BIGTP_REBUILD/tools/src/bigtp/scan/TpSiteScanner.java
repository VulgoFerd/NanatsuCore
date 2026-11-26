package bigtp.scan;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Inventories every bytecode site that touches the legacy TP key.
 *
 * <p>This tool is intentionally read-only: it opens a JAR, walks each class with ASM and
 * reports the enclosing method plus a window of instructions around each reference to the
 * TP NBT key. It never writes to the JAR.
 *
 * <p>Usage: {@code TpSiteScanner <input.jar> <output.tsv> [key]}
 */
public final class TpSiteScanner {

    private static final int BEFORE = 8;
    private static final int AFTER = 14;

    private TpSiteScanner() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("usage: TpSiteScanner <input.jar> <output.tsv> [key]");
            System.exit(2);
        }
        String key = args.length > 2 ? args[2] : "jrmcTpint";
        List<String> rows = new ArrayList<String>();
        int classesScanned = 0;

        try (ZipFile zip = new ZipFile(args[0])) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream in = zip.getInputStream(entry)) {
                    bytes = readAll(in);
                }
                classesScanned++;
                try {
                    new ClassReader(bytes).accept(new SiteCollector(key, name, rows), 0);
                } catch (RuntimeException ex) {
                    rows.add(name + "\t<unreadable>\t-1\t-1\t-1\t" + ex.getClass().getName() + ": " + ex.getMessage());
                }
            }
        }

        try (PrintWriter out = new PrintWriter(args[1], StandardCharsets.UTF_8.name())) {
            out.println("class\tmethod\tinsn_index\twindow_start\twindow_end\tcontext");
            for (String row : rows) {
                out.println(row);
            }
        }
        System.out.println("scanned classes: " + classesScanned);
        System.out.println("sites: " + rows.size());
        System.out.println("output: " + args[1]);
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream(8192);
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) > 0) {
            buf.write(chunk, 0, n);
        }
        return buf.toByteArray();
    }

    private static final class SiteCollector extends ClassVisitor {
        private final String key;
        private final String className;
        private final List<String> rows;

        SiteCollector(String key, String className, List<String> rows) {
            super(Opcodes.ASM9);
            this.key = key;
            this.className = className;
            this.rows = rows;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exceptions) {
            return new MethodCollector(key, className, name + desc, rows);
        }
    }

    private static final class Insn {
        final int opcode;
        final String text;

        Insn(int opcode, String text) {
            this.opcode = opcode;
            this.text = text;
        }
    }

    private static final class MethodCollector extends MethodVisitor {
        private final String key;
        private final String className;
        private final String methodId;
        private final List<String> rows;
        private final List<Insn> insns = new ArrayList<Insn>();
        private final java.util.Map<Label, String> labels = new java.util.IdentityHashMap<Label, String>();

        private String labelName(Label label) {
            String known = labels.get(label);
            if (known == null) {
                known = "L" + labels.size();
                labels.put(label, known);
            }
            return known;
        }

        MethodCollector(String key, String className, String methodId, List<String> rows) {
            super(Opcodes.ASM9);
            this.key = key;
            this.className = className;
            this.methodId = methodId;
            this.rows = rows;
        }

        private void add(int opcode, String text) {
            insns.add(new Insn(opcode, text));
        }

        @Override
        public void visitInsn(int opcode) {
            add(opcode, opcodeName(opcode));
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            add(opcode, opcodeName(opcode) + " " + operand);
        }

        @Override
        public void visitVarInsn(int opcode, int var) {
            add(opcode, opcodeName(opcode) + " " + var);
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            add(opcode, opcodeName(opcode) + " " + type);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            add(opcode, opcodeName(opcode) + " " + owner + "." + name + " : " + desc);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            add(opcode, opcodeName(opcode) + " " + owner + "." + name + desc);
        }

        @Override
        public void visitInvokeDynamicInsn(String name, String desc, Handle bsm, Object... bsmArgs) {
            add(Opcodes.INVOKEDYNAMIC, "INVOKEDYNAMIC " + name + desc);
        }

        @Override
        public void visitJumpInsn(int opcode, Label label) {
            add(opcode, opcodeName(opcode) + " -> " + labelName(label));
        }

        @Override
        public void visitLabel(Label label) {
            add(-1, labelName(label) + ":");
        }

        @Override
        public void visitLdcInsn(Object value) {
            add(Opcodes.LDC, "LDC " + describe(value));
            if (key.equals(value)) {
                int idx = insns.size() - 1;
                int from = Math.max(0, idx - BEFORE);
                int to = Math.min(insns.size() - 1, idx + 0);
                // window extends after the site; a second pass is unnecessary because reads
                // and writes follow the LDC immediately in every observed pattern.
                int end = idx;
                rows.add(className + "\t" + methodId + "\t" + idx + "\t" + from + "\t" + end
                        + "\t" + "pending");
            }
        }

        @Override
        public void visitEnd() {
            // Second pass: materialise the recorded windows now that the method is complete.
            List<String> rewritten = new ArrayList<String>(rows.size());
            for (int i = 0; i < rows.size(); i++) {
                String row = rows.get(i);
                if (!row.startsWith(className + "\t" + methodId + "\t") || !row.endsWith("\tpending")) {
                    rewritten.add(row);
                    continue;
                }
                String[] parts = row.split("\t", -1);
                int idx = Integer.parseInt(parts[2]);
                int from = Math.max(0, idx - BEFORE);
                int to = Math.min(insns.size() - 1, idx + AFTER);
                StringBuilder ctx = new StringBuilder();
                for (int j = from; j <= to; j++) {
                    if (j > from) {
                        ctx.append(" | ");
                    }
                    if (j == idx) {
                        ctx.append(">>");
                    }
                    ctx.append(insns.get(j).text);
                }
                rewritten.add(className + "\t" + methodId + "\t" + idx + "\t" + from + "\t" + to
                        + "\t" + ctx);
            }
            rows.clear();
            rows.addAll(rewritten);
        }

        private static String describe(Object value) {
            if (value instanceof String) {
                return "\"" + value + "\"";
            }
            if (value instanceof Type) {
                return ((Type) value).getDescriptor();
            }
            if (value instanceof Handle) {
                return value.toString();
            }
            return String.valueOf(value);
        }

        private static String opcodeName(int opcode) {
            return OpcodeNames.name(opcode);
        }
    }
}
