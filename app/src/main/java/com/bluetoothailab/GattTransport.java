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
}
