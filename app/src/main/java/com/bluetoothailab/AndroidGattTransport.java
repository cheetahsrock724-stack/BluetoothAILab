package com.bluetoothailab;

import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothStatusCodes;
import android.os.Build;

import java.util.UUID;

/**
 * Adapts the live BluetoothGatt to the plain-Java transport the session drives.
 *
 * <p>Resolves characteristics by UUID so the session can stay Android-free, and turns a revoked
 * Bluetooth permission into a rejected request instead of a crash.
 */
final class AndroidGattTransport implements GattTransport {

    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    private BluetoothGatt gatt;

    void setGatt(BluetoothGatt gatt) {
        this.gatt = gatt;
    }

    @Override
    public boolean requestMtu(int mtu) {
        try {
            return gatt != null && gatt.requestMtu(mtu);
        } catch (SecurityException e) {
            return false;
        }
    }

    @Override
    public boolean discoverServices() {
        try {
            return gatt != null && gatt.discoverServices();
        } catch (SecurityException e) {
            return false;
        }
    }

    @Override
    public boolean readCharacteristic(String characteristicUuid) {
        try {
            BluetoothGattCharacteristic characteristic = characteristic(characteristicUuid);
            return characteristic != null && gatt.readCharacteristic(characteristic);
        } catch (SecurityException e) {
            return false;
        }
    }

    @Override
    public boolean readDescriptor(String characteristicUuid, String descriptorUuid) {
        try {
            BluetoothGattCharacteristic characteristic = characteristic(characteristicUuid);
            if (characteristic == null) {
                return false;
            }
            for (BluetoothGattDescriptor descriptor : characteristic.getDescriptors()) {
                if (descriptor.getUuid().toString().equals(descriptorUuid)) {
                    return gatt.readDescriptor(descriptor);
                }
            }
            return false;
        } catch (SecurityException e) {
            return false;
        }
    }

    @Override
    public boolean writeCharacteristic(String characteristicUuid, byte[] value, boolean withoutResponse) {
        try {
            BluetoothGattCharacteristic characteristic = characteristic(characteristicUuid);
            if (characteristic == null) {
                return false;
            }
            int type = withoutResponse
                    ? BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    : BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            if (Build.VERSION.SDK_INT >= 33) {
                return gatt.writeCharacteristic(characteristic, value, type) == BluetoothStatusCodes.SUCCESS;
            }
            characteristic.setWriteType(type);
            characteristic.setValue(value);
            return gatt.writeCharacteristic(characteristic);
        } catch (SecurityException e) {
            return false;
        }
    }

    @Override
    public boolean setNotificationsEnabled(String characteristicUuid, boolean enabled) {
        try {
            BluetoothGattCharacteristic characteristic = characteristic(characteristicUuid);
            return characteristic != null && gatt.setCharacteristicNotification(characteristic, enabled);
        } catch (SecurityException e) {
            return false;
        }
    }

    @Override
    public boolean writeClientConfiguration(String characteristicUuid, byte[] value) {
        try {
            BluetoothGattCharacteristic characteristic = characteristic(characteristicUuid);
            if (characteristic == null) {
                return false;
            }
            BluetoothGattDescriptor descriptor = characteristic.getDescriptor(CCCD);
            if (descriptor == null) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= 33) {
                return gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS;
            }
            descriptor.setValue(value);
            return gatt.writeDescriptor(descriptor);
        } catch (SecurityException e) {
            return false;
        }
    }

    @Override
    public boolean requestConnectionPriority(int priority) {
        try {
            return gatt != null && gatt.requestConnectionPriority(priority);
        } catch (SecurityException e) {
            return false;
        }
    }

    @Override
    public boolean requestPhy(int txPhy, int rxPhy) {
        if (Build.VERSION.SDK_INT < 26) {
            return false;
        }
        try {
            if (gatt == null) {
                return false;
            }
            gatt.setPreferredPhy(txPhy, rxPhy, 0);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    private BluetoothGattCharacteristic characteristic(String characteristicUuid) {
        if (gatt == null) {
            return null;
        }
        for (BluetoothGattService service : gatt.getServices()) {
            for (BluetoothGattCharacteristic characteristic : service.getCharacteristics()) {
                if (characteristic.getUuid().toString().equals(characteristicUuid)) {
                    return characteristic;
                }
            }
        }
        return null;
    }
}
