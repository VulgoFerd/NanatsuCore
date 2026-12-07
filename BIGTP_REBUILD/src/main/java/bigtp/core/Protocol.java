package bigtp.core;

/**
 * Wire protocol of the BigTP statistics packet.
 *
 * <p>Background: the BigTP rebuild changed {@code JRMCorePStats2.curTP} from {@code int} to
 * {@code long} on the wire. Before this class existed the packet carried no identification at all,
 * so a peer running the stock (32-bit) JRMCore read 4 bytes where 8 were written and interpreted
 * every following field at the wrong offset — silently.
 *
 * <p>Every {@code JRMCorePStats2} payload now starts with an 8-byte header:
 *
 * <pre>
 *   int magic    = 0x42545032  ("BTP2")
 *   int version  = {@link #CURRENT_VERSION}
 * </pre>
 *
 * <p>{@code fromBytes} validates the header <em>before</em> reading any field:
 * <ul>
 *   <li>{@link #checkMinimumSize(int)} — a frame shorter than the header is refused with a
 *       readable message instead of Netty's {@code IndexOutOfBoundsException};</li>
 *   <li>{@link #checkMagic(int)} — a frame that does not start with {@link #MAGIC} is not a
 *       versioned BigTP packet (a stock JRMCore server, or a damaged frame) and is refused;</li>
 *   <li>{@link #checkVersion(int)} — a version this build does not implement is refused with the
 *       exact numbers, so the log says what to update.</li>
 * </ul>
 *
 * <p>Compatibility rule: client and server must run the same protocol version, i.e. the same
 * {@code JRMCore-*-bigtp-rebuild.jar}. {@link #MIN_SUPPORTED} / {@link #MAX_SUPPORTED} are a
 * range so a future build can accept the previous version deliberately; they are equal today
 * because no older versioned layout exists.
 *
 * <p>This class deliberately has no Minecraft, Netty or FML dependency: the validation logic is
 * unit tested offline, and the patcher emits the calls into the packet class.
 */
public final class Protocol {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    /** Magic prefix of a versioned BigTP stats payload: ASCII "BTP2". */
    public static final int MAGIC = 0x42545032;

    /** Layout implemented by this build. */
    public static final int CURRENT_VERSION = 2;

    /** Oldest layout this build can parse. Version 2 is the first versioned layout. */
    public static final int MIN_SUPPORTED = 2;

    /** Newest layout this build can parse. */
    public static final int MAX_SUPPORTED = 2;

    /** Bytes of header written before the payload: {@code int magic + int version}. */
    public static final int HEADER_BYTES = 8;

    /**
     * Fixed bytes after the header, before the attribute array: {@code long TP} (8) +
     * {@code int exp} (4) + {@code byte align} (1).
     */
    public static final int FIXED_BODY_BYTES = 13;

    /** Classification of a received header, also used by the offline tests. */
    public enum Status {
        /** Magic and version are both understood. */
        OK,
        /** Frame is shorter than the header. */
        TRUNCATED,
        /** Magic absent: a stock/older mod that never wrote a header, or a damaged frame. */
        MISSING_HEADER,
        /** Header present but the layout is older than {@link #MIN_SUPPORTED}. */
        TOO_OLD,
        /** Header present but the layout is newer than {@link #MAX_SUPPORTED}. */
        TOO_NEW
    }

    private Protocol() {
    }

    /** Classifies a header without throwing. */
    public static Status classify(int magic, int version) {
        if (magic != MAGIC) {
            return Status.MISSING_HEADER;
        }
        if (version < MIN_SUPPORTED) {
            return Status.TOO_OLD;
        }
        if (version > MAX_SUPPORTED) {
            return Status.TOO_NEW;
        }
        return Status.OK;
    }

    /** Classifies a frame that declared its own readable size. */
    public static Status classifyFrame(int readableBytes, int magic, int version) {
        if (readableBytes < HEADER_BYTES) {
            return Status.TRUNCATED;
        }
        return classify(magic, version);
    }

    /** Refuses a frame that cannot even contain the header. */
    public static void checkMinimumSize(int readableBytes) {
        if (readableBytes < HEADER_BYTES) {
            reject("frame too short: " + readableBytes + " byte(s), a versioned BigTP packet needs at"
                    + " least " + HEADER_BYTES + " (int magic + int version). The sender is not"
                    + " running the same JRMCore build.");
        }
    }

    /**
     * Total size of a stats payload that carries {@code attributeCount} attribute ints.
     *
     * <p>The attribute count is not written on the wire: both sides derive it from
     * {@code JRMCoreH.PlyrAttrbts.length}, which is why a peer on another build cannot be
     * detected from the payload itself — only from the header and from this expected size.
     */
    public static int frameBytes(int attributeCount) {
        int attributes = attributeCount < 0 ? 0 : attributeCount;
        return HEADER_BYTES + FIXED_BODY_BYTES + 4 * attributes;
    }

    /**
     * Refuses a frame that cannot hold the complete packet for {@code attributeCount} attributes.
     *
     * <p>{@link #checkMinimumSize} only proves the header fits. A frame that passes it can still
     * end before {@code readLong}, which would surface as Netty's
     * {@code IndexOutOfBoundsException} with no indication of which side is wrong. This check runs
     * before the first field is read and names both sizes.
     */
    public static void checkFrameSize(int readableBytes, int attributeCount) {
        checkMinimumSize(readableBytes);
        int attributes = attributeCount < 0 ? 0 : attributeCount;
        int expected = frameBytes(attributes);
        if (readableBytes < expected) {
            reject("truncated frame: " + readableBytes + " byte(s), a complete BigTP packet with "
                    + attributes + " attribute(s) needs " + expected + " (" + HEADER_BYTES
                    + " header + " + FIXED_BODY_BYTES + " fixed body + 4*" + attributes
                    + "). The sender is not running the same JRMCore build.");
        }
    }

    /**
     * {@link #checkFrameSize} for the attribute array itself, so a null array is treated as zero
     * attributes instead of failing with a {@code NullPointerException} inside the patched packet.
     */
    public static void checkFrameSize(int readableBytes, int[] attributes) {
        checkFrameSize(readableBytes, attributes == null ? 0 : attributes.length);
    }

    /** Refuses a payload that does not carry the BigTP magic. */
    public static void checkMagic(int magic) {
        if (magic != MAGIC) {
            reject("missing BigTP protocol header (magic 0x" + Integer.toHexString(magic)
                    + ", expected 0x" + Integer.toHexString(MAGIC) + "). The sender is a stock or"
                    + " older JRMCore build; client and server must run the same"
                    + " JRMCore-*-bigtp-rebuild.jar.");
        }
    }

    /** Refuses a layout version this build cannot interpret. */
    public static void checkVersion(int version) {
        if (version < MIN_SUPPORTED) {
            reject("protocol version " + version + " is older than the supported minimum "
                    + MIN_SUPPORTED + "; update the JRMCore build on the other side.");
        }
        if (version > MAX_SUPPORTED) {
            reject("protocol version " + version + " is newer than the supported maximum "
                    + MAX_SUPPORTED + "; update this JRMCore build.");
        }
    }

    /** One-line description used in the diagnostic log and in the audit reports. */
    public static String describe() {
        return "protocol v" + CURRENT_VERSION + " (magic 0x" + Integer.toHexString(MAGIC)
                + ", supported " + MIN_SUPPORTED + ".." + MAX_SUPPORTED + ", header "
                + HEADER_BYTES + " bytes)";
    }

    /** Human name of a status, for tests and diagnostics. */
    public static String name(Status status) {
        switch (status) {
            case OK:
                return "OK";
            case TRUNCATED:
                return "TRUNCATED";
            case MISSING_HEADER:
                return "MISSING_HEADER";
            case TOO_OLD:
                return "TOO_OLD";
            case TOO_NEW:
                return "TOO_NEW";
            default:
                return String.valueOf(status);
        }
    }

    private static void reject(String message) {
        String text = "BigTP protocol: " + message;
        // The log line is written before throwing so the server/client log keeps the reason even
        // when the Netty decoder only prints the exception class.
        BigTpLog.write("PROTO " + text);
        throw new ProtocolException(text);
    }
}
