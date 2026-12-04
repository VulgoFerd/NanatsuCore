package bigtp.tests;

import bigtp.core.BigTpLog;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/** Rotation, repeat collapsing and failure tolerance of {@link BigTpLog}. */
final class BigTpLogTests {

    private BigTpLogTests() {
    }

    private static File tmp(String name) {
        File f = new File(System.getProperty("java.io.tmpdir"),
                "bigtp-" + name + "-" + System.nanoTime() + ".log");
        f.delete();
        new File(f.getPath() + ".old").delete();
        return f;
    }

    static void enabledByDefault() {
        Assert.isTrue("log enabled without a flag", BigTpLog.enabled());
        Assert.equal("default threshold", BigTpLog.DEFAULT_MAX_BYTES, BigTpLog.maxBytes());
    }

    static void writesTimestampedLines() throws IOException {
        File f = tmp("writes");
        BigTpLog.configure(f, 65536L);
        BigTpLog.reset();
        BigTpLog.write("linha de teste");
        String text = read(f);
        Assert.isTrue("line written", text.contains("linha de teste"));
        Assert.isTrue("line is timestamped", text.indexOf(':') == 2);
        f.delete();
    }

    static void rotatesAtTheLimit() throws IOException {
        File f = tmp("rotate");
        BigTpLog.configure(f, 600L);
        BigTpLog.reset();
        for (int i = 0; i < 200; i++) {
            BigTpLog.write("linha de diagnostico numero " + i);
        }
        Assert.isTrue("file exists", f.isFile());
        // Limit plus one full line: the file is checked before every append.
        Assert.isTrue("file stays bounded (was " + f.length() + ")", f.length() <= 700L);
        Assert.isTrue("previous file was rotated", new File(f.getPath() + ".old").isFile());
        f.delete();
        new File(f.getPath() + ".old").delete();
    }

    static void collapsesRepeatedLines() throws IOException {
        File f = tmp("repeats");
        BigTpLog.configure(f, 65536L);
        BigTpLog.reset();
        BigTpLog.write("mesma linha");
        BigTpLog.write("mesma linha");
        BigTpLog.write("mesma linha");
        BigTpLog.write("outra linha");
        String text = read(f);
        Assert.isTrue("repeated line written once", occurrences(text, "mesma linha") == 1);
        Assert.isTrue("repeat count reported", text.contains("repetida 2x"));
        Assert.isTrue("new line still written", text.contains("outra linha"));
        f.delete();
    }

    static void createsMissingDirectories() throws IOException {
        File base = new File(System.getProperty("java.io.tmpdir"),
                "bigtp-journal-" + System.nanoTime());
        File target = new File(new File(base, "logs"), "bigtp-debug.log");
        BigTpLog.configure(target, 65536L);
        BigTpLog.reset();
        BigTpLog.write("diretorio criado");
        Assert.isTrue("directory created", target.isFile());
        Assert.isTrue("line written", read(target).contains("diretorio criado"));
        target.delete();
        new File(base, "logs").delete();
        base.delete();
    }

    static void survivesAnUnwritablePath() {
        File dir = new File(System.getProperty("java.io.tmpdir"),
                "bigtp-dir-" + System.nanoTime());
        dir.mkdirs();
        BigTpLog.configure(dir, 4096L);
        BigTpLog.reset();
        // Writing into a directory fails with IOException; it must not escape.
        BigTpLog.write("nao deve lancar");
        BigTpLog.configure(tmp("recover"), 4096L);
        BigTpLog.write("volta a escrever");
        Assert.isTrue("logging never throws", true);
        dir.delete();
    }

    private static String read(File f) throws IOException {
        byte[] buf = new byte[(int) f.length()];
        FileInputStream in = new FileInputStream(f);
        try {
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n < 0) {
                    break;
                }
                off += n;
            }
        } finally {
            in.close();
        }
        return new String(buf, "UTF-8");
    }

    private static int occurrences(String text, String needle) {
        int count = 0;
        for (int i = text.indexOf(needle); i >= 0; i = text.indexOf(needle, i + 1)) {
            count++;
        }
        return count;
    }
}
