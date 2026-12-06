package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GattFailuresTest {

    @Test
    public void theAuthenticationAndEncryptionCodesSuggestABond() {
        assertTrue(GattFailures.requiresBond(GattFailures.INSUFFICIENT_AUTHENTICATION));
        assertTrue(GattFailures.requiresBond(GattFailures.INSUFFICIENT_ENCRYPTION));
        assertTrue(GattFailures.requiresBond(GattFailures.AUTHENTICATION_FAILED));
    }

    @Test
    public void otherFailuresAreNotBlamedOnBonding() {
        assertFalse(GattFailures.requiresBond(GattFailures.SUCCESS));
        assertFalse(GattFailures.requiresBond(GattFailures.CONNECTION_TIMEOUT));
        assertFalse(GattFailures.requiresBond(GattFailures.LIMITED_RESOURCES));
        assertFalse(GattFailures.requiresBond(GattFailures.TERMINATED_BY_PEER));
        assertFalse(GattFailures.requiresBond(GattFailures.TERMINATED_BY_HOST));
        assertFalse("133 has many causes and must not be presented as a bond problem",
                GattFailures.requiresBond(GattFailures.GENERIC_ERROR));
        assertFalse(GattFailures.requiresBond(999));
    }

    @Test
    public void eachKnownCodeGetsItsOwnExplanation() {
        assertEquals("The link closed without an error status.", GattFailures.explain(0));
        assertEquals("The peripheral requires authentication; bond it and connect again.",
                GattFailures.explain(5));
        assertEquals("The connection attempt timed out before the peripheral answered.",
                GattFailures.explain(8));
        assertEquals("The Bluetooth controller rejected the connection for lack of resources.",
                GattFailures.explain(13));
        assertEquals("The peripheral requires an encrypted link; bond it and connect again.",
                GattFailures.explain(15));
        assertEquals("The peripheral closed the connection.", GattFailures.explain(19));
        assertEquals("The local Bluetooth stack closed the connection.", GattFailures.explain(22));
    }

    @Test
    public void theGenericErrorNamesItsLikelyCausesWithoutClaimingOne() {
        String explained = GattFailures.explain(GattFailures.GENERIC_ERROR);

        assertTrue(explained.contains("133"));
        assertTrue(explained.contains("stale GATT cache"));
        assertTrue(explained.contains("missing bond"));
    }

    @Test
    public void anUnknownCodeIsReportedWithItsNumber() {
        assertEquals("The connection failed with status 999.", GattFailures.explain(999));
        assertEquals("The connection failed with status -1.", GattFailures.explain(-1));
    }

    @Test
    public void everyExplanationIsOneSentenceThatEndsWithAPeriod() {
        int[] codes = {0, 5, 8, 13, 15, 19, 22, 133, 137, 999};
        for (int code : codes) {
            String explained = GattFailures.explain(code);
            assertTrue(explained, explained.endsWith("."));
            assertTrue(explained, !explained.contains(".."));
        }
    }
}
