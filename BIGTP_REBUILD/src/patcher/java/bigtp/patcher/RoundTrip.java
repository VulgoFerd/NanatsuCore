package bigtp.patcher;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Map;

/** Diagnostic helper: checks whether re-emitting a class preserves a readable class file. */
public final class RoundTrip {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    public static void main(String[] args) throws Exception {
        Map<String, byte[]> entries = TpPatcher.read(new java.io.File(args[0]));
        String target = args[1];
        byte[] original = entries.get(target + ".class");
        if (original == null) {
            System.out.println("missing " + target);
            return;
        }
        for (int mode : new int[] {ClassWriter.COMPUTE_MAXS, ClassWriter.COMPUTE_FRAMES}) {
            ClassNode cn = new ClassNode();
            new ClassReader(original).accept(cn, 0);
            ClassWriter cw = new ClassWriter(mode) {
                @Override
                protected String getCommonSuperClass(String a, String b) {
                    try {
                        return super.getCommonSuperClass(a, b);
                    } catch (Throwable t) {
                        return "java/lang/Object";
                    }
                }
            };
            try {
                cn.accept(cw);
            } catch (Throwable t) {
                System.out.println("mode " + mode + ": write failed: " + t);
                continue;
            }
            byte[] out = cw.toByteArray();
            try {
                new ClassReader(out).accept(new ClassNode(), 0);
                System.out.println("mode " + mode + ": round trip OK, " + original.length
                        + " -> " + out.length + " bytes");
            } catch (Throwable t) {
                System.out.println("mode " + mode + ": round trip FAILED (" + t
                        + "), " + original.length + " -> " + out.length + " bytes");
                // Report per-method instruction counts to find the oversized method.
                for (MethodNode mn : cn.methods) {
                    if (mn.instructions.size() > 2000) {
                        System.out.println("   large method: " + mn.name + mn.desc
                                + " instructions=" + mn.instructions.size());
                    }
                }
            }
        }
    }
}
