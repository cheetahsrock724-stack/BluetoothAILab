package com.bluetoothailab;

/**
 * The GATT requests a session needs.
 *
 * <p>Implemented on Android by a thin adapter over the live BluetoothGatt and in tests by a fake,
 * so the session state machine (ordering, matching, timeouts, MTU limits) is JVM-testable.
 * Every method returns false when the stack rejected the request; results arrive later through the
 * session's callback entry points.
 */
public interface GattTransport {

    boolean requestMtu(int mtu);

    boolean discoverServices();

    boolean readCharacteristic(String characteristicUuid);

    boolean readDescriptor(String characteristicUuid, String descriptorUuid);

    boolean writeCharacteristic(String characteristicUuid, byte[] value, boolean withoutResponse);

    boolean setNotificationsEnabled(String characteristicUuid, boolean enabled);

    boolean writeClientConfiguration(String characteristicUuid, byte[] value);

    /**
     * Asks Android for a connection priority (0 balanced, 1 high, 2 low power). Optional: a fake
     * transport, or a stack that cannot tune the link, returns false and the session logs that.
     */
    default boolean requestConnectionPriority(int priority) {
        return false;
    }

    /** Asks for a preferred LE PHY (1 = 1M, 2 = 2M). Optional, as above. */
    default boolean requestPhy(int txPhy, int rxPhy) {
        return false;
    }
}
