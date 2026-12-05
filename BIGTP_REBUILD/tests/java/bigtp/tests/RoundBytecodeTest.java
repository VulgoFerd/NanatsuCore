package bigtp.tests;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Runs {@code round(double,int,int)} taken from a real JAR.
 *
 * <p>A copy of {@code JinRyuu/JRMCore/JRMCoreH.class} is stripped down to the rounding methods
 * (the class itself references Minecraft types, which are not on the offline classpath) and loaded
 * in its own class loader. The method body is the bytecode that ships, not a stub.
 *
 * <p>Usage: {@code RoundBytecodeTest <patched.jar> <original.jar>}
 */
public final class RoundBytecodeTest {

    private RoundBytecodeTest() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("usage: RoundBytecodeTest <patched.jar> <original.jar>");
            System.exit(2);
        }
        int failed = 0;
        failed += checkPatched(new File(args[0]));
        failed += checkStock(new File(args[1]));
        if (failed > 0) {
            System.exit(1);
        }
        System.out.println("=== round bytecode: OK ===");
    }

    private static int checkPatched(File jar) throws Exception {
        Class<?> jrmc = loadRoundOnly(jar, "JinRyuu/JRMCore/JRMCoreH");
        Method round = roundDouble(jrmc);
        int failed = 0;
        failed += expect("patched: round(+Inf,2,4)", round, Double.POSITIVE_INFINITY,
                Double.POSITIVE_INFINITY);
        failed += expect("patched: round(NaN,1,4)", round, Double.NaN, Double.NaN);
        failed += expect("patched: round(1234.567,2,1)", round, 1234.567, 1234.57);
        failed += expect("patched: round(1.0E7,0,4)", round, 1.0E7, 1.0E7);
        failed += expect("patched: round(4294970330.0,2,4)", round, 4294970330.0, 4294970330.0);
        return failed;
    }

    /** The stock JAR must reproduce the crash, which is what makes the fix meaningful. */
    private static int checkStock(File jar) throws Exception {
        Class<?> jrmc = loadRoundOnly(jar, "JinRyuu/JRMCore/JRMCoreH");
        Method round = roundDouble(jrmc);
        try {
            Object got = round.invoke(null, Double.POSITIVE_INFINITY, 2, 4);
            System.out.println("FAIL stock: round(+Inf) returned " + got + " instead of throwing");
            return 1;
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            boolean nfe = cause instanceof NumberFormatException;
            System.out.println((nfe ? "PASS" : "FAIL") + " stock: round(+Inf) throws " + cause);
            return nfe ? 0 : 1;
        }
    }

    private static int expect(String what, Method m, double input, double expected)
            throws Exception {
        Object got;
        try {
            got = m.invoke(null, input, 2, 4);
        } catch (InvocationTargetException e) {
            System.out.println("FAIL " + what + " threw " + e.getCause());
            return 1;
        }
        double actual = (Double) got;
        boolean ok = (Double.isNaN(expected) && Double.isNaN(actual))
                || Double.compare(expected, actual) == 0;
        System.out.println((ok ? "PASS " : "FAIL ") + what + " = " + actual);
        return ok ? 0 : 1;
    }

    private static Method roundDouble(Class<?> type) {
        for (Method m : type.getMethods()) {
            if (m.getName().equals("round") && m.getParameterCount() == 3
                    && m.getParameterTypes()[0] == double.class) {
                return m;
            }
        }
        throw new AssertionError("round(double,int,int) not found");
    }

    /** Extracts the class, keeps only the rounding methods, and loads it in a child loader. */
    private static Class<?> loadRoundOnly(File jar, String entryName) throws Exception {
        byte[] raw = readEntry(jar, entryName + ".class");
        ClassNode cn = new ClassNode();
        new ClassReader(raw).accept(cn, 0);
        cn.superName = "java/lang/Object";
        cn.interfaces.clear();
        cn.fields.clear();
        cn.outerClass = null;
        cn.outerMethod = null;
        cn.outerMethodDesc = null;
        List<MethodNode> keep = new ArrayList<MethodNode>();
        for (MethodNode mn : cn.methods) {
            if (mn.name.equals("round") && (mn.desc.equals("(DII)D") || mn.desc.equals("(FII)F"))) {
                keep.add(mn);
            }
        }
        if (keep.size() != 2) {
            throw new AssertionError("expected two round methods in " + jar + ", found " + keep.size());
        }
        cn.methods.clear();
        cn.methods.addAll(keep);
        ClassWriter cw = new ClassWriter(0);
        cn.accept(cw);
        byte[] stripped = cw.toByteArray();

        File dir = new File(System.getProperty("java.io.tmpdir"), "bigtp-round-" + System.nanoTime());
        File target = new File(dir, entryName + ".class");
        if (!target.getParentFile().mkdirs() && !target.getParentFile().isDirectory()) {
            throw new IllegalStateException("cannot create " + target.getParentFile());
        }
        FileOutputStream out = new FileOutputStream(target);
        try {
            out.write(stripped);
        } finally {
            out.close();
        }
        // The patched method delegates to bigtp.core.SafeRound; copy it into the same isolated
        // loader so the call resolves exactly as it does inside the game.
        byte[] helper = readEntryIfPresent(jar, "bigtp/core/SafeRound.class");
        if (helper != null) {
            File helperFile = new File(dir, "bigtp/core/SafeRound.class");
            if (!helperFile.getParentFile().isDirectory() && !helperFile.getParentFile().mkdirs()) {
                throw new IllegalStateException("cannot create " + helperFile.getParentFile());
            }
            FileOutputStream helperOut = new FileOutputStream(helperFile);
            try {
                helperOut.write(helper);
            } finally {
                helperOut.close();
            }
        }
        URLClassLoader loader = new URLClassLoader(new URL[] {dir.toURI().toURL()}, null);
        return loader.loadClass(entryName.replace('/', '.'));
    }

    private static byte[] readEntry(File jar, String name) throws Exception {
        ZipFile zip = new ZipFile(jar);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.getName().equals(name)) {
                    InputStream in = zip.getInputStream(e);
                    java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    int n;
                    while ((n = in.read(chunk)) > 0) {
                        buffer.write(chunk, 0, n);
                    }
                    in.close();
                    return buffer.toByteArray();
                }
            }
        } finally {
            zip.close();
        }
        throw new AssertionError(name + " not found in " + jar);
    }

    private static byte[] readEntryIfPresent(File jar, String name) {
        try {
            return readEntry(jar, name);
        } catch (AssertionError e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }
}
