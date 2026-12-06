package com.bluetoothailab;

/**
 * Bond (pairing) state of a device, in plain Java so the labels can be tested on the JVM.
 *
 * <p>The numbers mirror {@code android.bluetooth.BluetoothDevice}, which this class deliberately
 * does not import: the app has to render the state in device cards and the activity log, and a bond
 * transition arrives as two plain ints in a broadcast.
 */
public final class BondState {

    public static final int NONE = 10;
    public static final int BONDING = 11;
    public static final int BONDED = 12;

    private BondState() {
    }

    public static boolean isBonded(int state) {
        return state == BONDED;
    }

    /** Short uppercase label for a device card or log line. */
    public static String label(int state) {
        if (state == BONDED) {
            return "BONDED";
        }
        if (state == BONDING) {
            return "BONDING…";
        }
        if (state == NONE) {
            return "NOT BONDED";
        }
        return "BOND UNKNOWN";
    }
}
