package bigtp.tests;

import bigtp.core.BigTpLog;
import bigtp.core.Protocol;
import bigtp.core.ProtocolException;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/** Version negotiation of the stats packet: accepted, truncated, stock, older and newer. */
final class ProtocolTests {

    private ProtocolTests() {
    }

    static void suiteRedirectsTheLog() {
        File f = new File(System.getProperty("java.io.tmpdir"),
                "bigtp-suite-" + System.nanoTime() + ".log");
        BigTpLog.configure(f, 1L << 20);
        BigTpLog.reset();
        Assert.equal("suite log threshold", 1L << 20, BigTpLog.maxBytes());
    }

    static void acceptsCurrentVersion() {
        Assert.equal("current header", Protocol.Status.OK,
                Protocol.classify(Protocol.MAGIC, Protocol.CURRENT_VERSION));
        Protocol.checkMinimumSize(Protocol.HEADER_BYTES);
        Protocol.checkMagic(Protocol.MAGIC);
        Protocol.checkVersion(Protocol.CURRENT_VERSION);
    }

    static void refusesTruncatedFrame() {
        Assert.equal("short frame", Protocol.Status.TRUNCATED,
                Protocol.classifyFrame(Protocol.HEADER_BYTES - 1, Protocol.MAGIC,
                        Protocol.CURRENT_VERSION));
        Assert.throwsProtocol("a 0-byte frame is refused", new Runnable() {
            @Override
            public void run() {
                Protocol.checkMinimumSize(0);
            }
        });
        Assert.throwsProtocol("a 4-byte frame is refused", new Runnable() {
            @Override
            public void run() {
                Protocol.checkMinimumSize(4);
            }
        });
    }

    /** A frame that passes the header check but ends before a field must be refused, not read. */
    static void refusesAFrameThatEndsInsideThePayload() {
        int attributes = 6;
        int complete = Protocol.frameBytes(attributes);
        Assert.equal("layout is 8 + 13 + 4*attrs", 8 + 13 + 4 * attributes, complete);
        // Exactly the expected size is accepted.
        Protocol.checkFrameSize(complete, attributes);
        Protocol.checkFrameSize(complete, new int[attributes]);
        // One byte short is refused before readLong/readInt/readByte are reached.
        Assert.throwsProtocol("a frame one byte short is refused", new Runnable() {
            @Override
            public void run() {
                Protocol.checkFrameSize(complete - 1, 6);
            }
        });
        Assert.throwsProtocol("a header-only frame is refused", new Runnable() {
            @Override
            public void run() {
                Protocol.checkFrameSize(Protocol.HEADER_BYTES, 6);
            }
        });
        // A missing attribute array cannot turn into an NPE: it is read as zero attributes.
        Protocol.checkFrameSize(8 + 13, (int[]) null);
        Assert.throwsProtocol("a negative count is treated as zero and can still truncate",
                new Runnable() {
                    @Override
                    public void run() {
                        Protocol.checkFrameSize(8 + 12, -1);
                    }
                });
    }

    static void refusesStockPacket() {
        // The stock JRMCore packet starts with curTP (an int) and has no magic at all.
        Assert.equal("stock packet", Protocol.Status.MISSING_HEADER,
                Protocol.classify(1_500_000_000, 0));
        Assert.equal("stock packet, header-sized", Protocol.Status.MISSING_HEADER,
                Protocol.classifyFrame(64, 1_500_000_000, 0));
        Assert.throwsProtocol("a stock frame is refused", new Runnable() {
            @Override
            public void run() {
                Protocol.checkMagic(1_500_000_000);
            }
        });
    }

    static void refusesOlderVersion() {
        int older = Protocol.MIN_SUPPORTED - 1;
        Assert.equal("older version", Protocol.Status.TOO_OLD,
                Protocol.classify(Protocol.MAGIC, older));
        final int v = older;
        Assert.throwsProtocol("an older layout is refused", new Runnable() {
            @Override
            public void run() {
                Protocol.checkVersion(v);
            }
        });
    }

    static void refusesNewerVersion() {
        int newer = Protocol.MAX_SUPPORTED + 1;
        Assert.equal("newer version", Protocol.Status.TOO_NEW,
                Protocol.classify(Protocol.MAGIC, newer));
        final int v = newer;
        Assert.throwsProtocol("a newer layout is refused", new Runnable() {
            @Override
            public void run() {
                Protocol.checkVersion(v);
            }
        });
    }

    static void refusesGarbageVersion() {
        Assert.equal("negative version", Protocol.Status.TOO_OLD,
                Protocol.classify(Protocol.MAGIC, -1));
        Assert.equal("maximum int version", Protocol.Status.TOO_NEW,
                Protocol.classify(Protocol.MAGIC, Integer.MAX_VALUE));
    }

    static void describesTheLayout() {
        String text = Protocol.describe();
        Assert.isTrue("describes the version", text.contains("v" + Protocol.CURRENT_VERSION));
        Assert.isTrue("describes the magic",
                text.contains(Integer.toHexString(Protocol.MAGIC)));
        Assert.isTrue("describes the range",
                text.contains(Protocol.MIN_SUPPORTED + ".." + Protocol.MAX_SUPPORTED));
    }

    static void rejectionsAreLogged() throws IOException {
        File f = new File(System.getProperty("java.io.tmpdir"),
                "bigtp-proto-" + System.nanoTime() + ".log");
        f.delete();
        BigTpLog.configure(f, 1L << 20);
        BigTpLog.reset();
        try {
            Protocol.checkMagic(0x1234);
        } catch (ProtocolException expected) {
            // The rejection is the point of the test.
        }
        String text = read(f);
        Assert.isTrue("rejection logged", text.contains("PROTO"));
        Assert.isTrue("log names the protocol", text.contains("protocol"));
        f.delete();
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
}
