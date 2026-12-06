package com.bluetoothailab;

/**
 * Orders observed devices the way a scanner should read: strongest signal first, newest as the
 * tie-break, and an unreported signal last.
 *
 * <p>Android sometimes reports no RSSI at all. Treating that as 0 dBm would put an unknown device
 * above a strong one, so "not reported" sorts below every real measurement. Plain Java so the
 * ordering is unit tested rather than hidden in an Activity comparator.
 */
public final class ScanOrder {

    private ScanOrder() {
    }

    /** Negative when the first row belongs above the second in the list. */
    public static int compare(int rssiA, long seenA, int rssiB, long seenB) {
        boolean unknownA = rssiA == 0;
        boolean unknownB = rssiB == 0;
        if (unknownA != unknownB) {
            return unknownA ? 1 : -1;
        }
        if (rssiA != rssiB) {
            return Integer.compare(rssiB, rssiA);
        }
        return Long.compare(seenB, seenA);
    }
}
