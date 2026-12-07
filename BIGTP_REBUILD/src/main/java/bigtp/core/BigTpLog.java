package bigtp.core;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Bounded diagnostic log of the BigTP runtime.
 *
 * <p>Replaces the previous unbounded {@code bigtp-debug.log} writer, which opened and closed the
 * file on every line and never rotated. That file grows for the whole uptime of the server (it
 * reached ~1 MB in ~2 h of testing) while being written from the server thread.
 *
 * <p>This class keeps the diagnostic value and bounds the cost:
 * <ul>
 *   <li>rotation: {@code bigtp-debug.log} becomes {@code bigtp-debug.old.log} when it passes
 *       {@link #maxBytes()}, so at most two bounded files exist;</li>
 *   <li>repeats: identical lines closer than 500 ms are collapsed into one summary line, because
 *       a single login repeats the same {@code setCompat} line many times per second;</li>
 *   <li>switch: {@code -Dbigtp.log=0} (or {@code false}/{@code off}) disables the file
 *       completely, for a production server that does not want diagnostics;</li>
 *   <li>failures: every {@link IOException} is swallowed, so a full or read-only disk can never
 *       break gameplay or the server thread.</li>
 * </ul>
 */
public final class BigTpLog {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    /** Default rotation threshold: 1 MiB per file, so at most 2 MiB in total. */
    public static final long DEFAULT_MAX_BYTES = 1L << 20;

    /** Identical lines closer than this are collapsed into a repeat counter. */
    private static final long REPEAT_WINDOW_MILLIS = 500L;

    /** Whether the log is written at all ({@code -Dbigtp.log=0} disables it). */
    private static final boolean ENABLED = !disabled(System.getProperty("bigtp.log"));

    private static File file = new File("bigtp-debug.log");
    private static long maxBytes = DEFAULT_MAX_BYTES;
    private static String lastMessage;
    private static long lastAt;
    private static int repeats;

    private BigTpLog() {
    }

    /** False when the log is disabled by {@code -Dbigtp.log=0}. */
    public static boolean enabled() {
        return ENABLED;
    }

    /** File currently written; also used by the tests and by diagnostics. */
    public static File file() {
        return file;
    }

    /** Current rotation threshold. */
    public static long maxBytes() {
        return maxBytes;
    }

    /**
     * Redirects the log and its rotation threshold.
     *
     * <p>Only used by tests and by a diagnostic run; gameplay never calls it, so the destination
     * stays {@code bigtp-debug.log} in the game directory.
     */
    public static void configure(File target, long limit) {
        if (target != null) {
            file = target;
        }
        if (limit > 0L) {
            maxBytes = limit;
        }
        reset();
    }

    /** Forgets the repeat state (tests, and after a rotation). */
    public static synchronized void reset() {
        lastMessage = null;
        lastAt = 0L;
        repeats = 0;
    }

    /** Appends one line, rotating the file and collapsing repeated lines. */
    public static synchronized void write(String message) {
        if (!ENABLED || message == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (message.equals(lastMessage) && now - lastAt < REPEAT_WINDOW_MILLIS) {
            repeats++;
            lastAt = now;
            return;
        }
        StringBuilder out = new StringBuilder(message.length() + 48);
        if (repeats > 0) {
            out.append(stamp(now)).append(" . linha anterior repetida ").append(repeats)
                    .append("x").append(System.lineSeparator());
            repeats = 0;
        }
        out.append(stamp(now)).append(' ').append(message).append(System.lineSeparator());
        lastMessage = message;
        lastAt = now;
        append(out.toString());
    }

    private static void append(String text) {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) {
                // A dedicated log directory is created on first use; if it cannot be created the
                // write below fails and is swallowed like any other I/O problem.
                parent.mkdirs();
            }
            if (file.length() > maxBytes) {
                rotate();
            }
            FileWriter w = new FileWriter(file, true);
            try {
                w.write(text);
            } finally {
                w.close();
            }
        } catch (IOException ignored) {
            // Diagnostics must never break gameplay or the server thread.
        }
    }

    private static void rotate() {
        File old = new File(file.getPath() + ".old");
        old.delete();
        if (!file.renameTo(old)) {
            // Windows can refuse the rename while a handle is open; truncating keeps the bound.
            file.delete();
        }
    }

    private static String stamp(long now) {
        return new SimpleDateFormat("HH:mm:ss.SSS").format(new Date(now));
    }

    private static boolean disabled(String value) {
        return value != null
                && ("0".equals(value) || "false".equalsIgnoreCase(value)
                        || "off".equalsIgnoreCase(value));
    }
}
