package com.bluetoothailab;

/**
 * What a failed GATT connection's status code means, and which codes mean the peripheral wants a
 * bond before it will talk.
 *
 * <p>Plain Java so the mapping is unit tested rather than guessed at runtime. The numbers mirror the
 * constants Android reports through {@code onConnectionStateChange}; several of them look alike
 * (5, 15 and 137 are all about authentication or encryption) and 133 is the catch-all that most
 * explanations get wrong, so the app says what is known and what to try instead of inventing a
 * specific cause.
 */
public final class GattFailures {

    public static final int SUCCESS = 0;
    public static final int INSUFFICIENT_AUTHENTICATION = 5;
    public static final int CONNECTION_TIMEOUT = 8;
    public static final int LIMITED_RESOURCES = 13;
    public static final int INSUFFICIENT_ENCRYPTION = 15;
    public static final int TERMINATED_BY_PEER = 19;
    public static final int TERMINATED_BY_HOST = 22;
    public static final int GENERIC_ERROR = 133;
    public static final int AUTHENTICATION_FAILED = 137;

    private GattFailures() {
    }

    /** True for the codes a fresh bond is a plausible fix for. */
    public static boolean requiresBond(int statusCode) {
        return statusCode == INSUFFICIENT_AUTHENTICATION
                || statusCode == INSUFFICIENT_ENCRYPTION
                || statusCode == AUTHENTICATION_FAILED;
    }

    /** One sentence for the activity log: what happened, and the next thing worth trying. */
    public static String explain(int statusCode) {
        switch (statusCode) {
            case SUCCESS:
                return "The link closed without an error status.";
            case INSUFFICIENT_AUTHENTICATION:
                return "The peripheral requires authentication; bond it and connect again.";
            case CONNECTION_TIMEOUT:
                return "The connection attempt timed out before the peripheral answered.";
            case LIMITED_RESOURCES:
                return "The Bluetooth controller rejected the connection for lack of resources.";
            case INSUFFICIENT_ENCRYPTION:
                return "The peripheral requires an encrypted link; bond it and connect again.";
            case TERMINATED_BY_PEER:
                return "The peripheral closed the connection.";
            case TERMINATED_BY_HOST:
                return "The local Bluetooth stack closed the connection.";
            case GENERIC_ERROR:
                return "Android reported a generic GATT error (133); this often follows a failed"
                        + " discovery, a missing bond, or a stale GATT cache.";
            case AUTHENTICATION_FAILED:
                return "The peripheral rejected the operation because authentication failed;"
                        + " bond the device and retry.";
            default:
                return "The connection failed with status " + statusCode + ".";
        }
    }
}
