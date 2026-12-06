package com.bluetoothailab;

/**
 * Normalises the signal value Android reports for a Classic discovery result.
 *
 * <p>{@code BluetoothDevice.EXTRA_RSSI} is missing on some stacks, in which case the lookup returns
 * {@link Short#MIN_VALUE} (plus a few vendors report values outside the Bluetooth range). Those are
 * "not reported", not an extremely weak signal, so they become 0 and sort with the unknown rows.
 * Plain Java so the rule is unit tested.
 */
final class Rssi {

    private Rssi() {
    }

    static int of(int reported) {
        if (reported > 0 || reported < -127) {
            return 0;
        }
        return reported;
    }
}
