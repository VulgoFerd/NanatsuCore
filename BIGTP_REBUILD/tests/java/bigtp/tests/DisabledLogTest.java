package bigtp.tests;

import bigtp.core.BigTpLog;

import java.io.File;

/**
 * Verification of {@code -Dbigtp.log=0}.
 *
 * <p>Kept out of {@link TestRunner} on purpose: the switch is read once, when
 * {@link BigTpLog} is initialised, so it can only be tested in a JVM started with the property.
 * The build pipeline runs this class with {@code -Dbigtp.log=0}.
 */
public final class DisabledLogTest {

    private DisabledLogTest() {
    }

    public static void main(String[] args) {
        File target = new File(System.getProperty("java.io.tmpdir"),
                "bigtp-disabled-" + System.nanoTime() + ".log");
        target.delete();
        try {
            if (BigTpLog.enabled()) {
                System.out.println("FAIL log: expected the log to be disabled by -Dbigtp.log=0");
                System.exit(1);
            }
            BigTpLog.configure(target, 4096L);
            BigTpLog.write("nao deve criar arquivo");
            if (target.exists()) {
                System.out.println("FAIL log: a disabled log created " + target);
                System.exit(1);
            }
            System.out.println("PASS log: -Dbigtp.log=0 disables the diagnostic file");
        } finally {
            target.delete();
        }
    }
}
