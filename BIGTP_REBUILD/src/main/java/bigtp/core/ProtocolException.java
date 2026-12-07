package bigtp.core;

/**
 * Controlled rejection of an incompatible BigTP network packet.
 *
 * <p>Thrown from {@code JRMCorePStats2.fromBytes} before any field is read, so an incompatible
 * peer can never leave a half-parsed packet behind: the connection is dropped with a readable
 * reason instead of the fields being interpreted at the wrong offsets.
 */
public class ProtocolException extends RuntimeException {
    private static final String __vulgo_ferd_sig = "VulgoFerd";


    private static final long serialVersionUID = 1L;

    public ProtocolException(String message) {
        super(message);
    }
}
