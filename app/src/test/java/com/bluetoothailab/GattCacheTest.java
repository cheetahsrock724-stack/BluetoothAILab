package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GattCacheTest {

    @Test
    public void successWithNoServicesIsTheStaleSymptom() {
        assertTrue(GattCache.looksStale(true, 0));
    }

    @Test
    public void realServicesOrAFailedDiscoveryAreNotStale() {
        assertFalse("a peripheral with services is just a peripheral", GattCache.looksStale(true, 3));
        assertFalse("a failed discovery is a different failure, not a cache problem",
                GattCache.looksStale(false, 0));
        assertFalse(GattCache.looksStale(false, 3));
    }

    @Test
    public void onlyOneAutomaticRefreshIsAllowedPerConnection() {
        assertTrue(GattCache.shouldRefreshAutomatically(0));
        assertFalse("a second attempt would churn the radio without new information",
                GattCache.shouldRefreshAutomatically(1));
        assertFalse(GattCache.shouldRefreshAutomatically(2));
        assertEquals(1, GattCache.MAX_AUTOMATIC_REFRESHES);
    }
}
