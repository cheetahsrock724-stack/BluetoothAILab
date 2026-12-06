package com.bluetoothailab;

/**
 * When a peripheral's attribute table looks stale, and how often the app may rebuild it on its own.
 *
 * <p>Android caches a device's services until the GATT link is closed, so the only supported way for
 * an app to force a re-read is to drop the link and open a new one. A successful discovery that
 * returns no services at all is the usual symptom of a stale or empty table, and one automatic
 * rebuild per connection is enough: looping would just churn the radio.
 *
 * <p>Plain Java so the decision is unit tested.
 */
public final class GattCache {

    public static final int MAX_AUTOMATIC_REFRESHES = 1;

    private GattCache() {
    }

    /** Discovery succeeded but the stack reported nothing, which is not a real empty peripheral. */
    public static boolean looksStale(boolean discoverySucceeded, int serviceCount) {
        return discoverySucceeded && serviceCount == 0;
    }

    public static boolean shouldRefreshAutomatically(int refreshesSoFar) {
        return refreshesSoFar < MAX_AUTOMATIC_REFRESHES;
    }
}
