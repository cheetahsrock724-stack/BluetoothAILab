package com.bluetoothailab;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScanErrorTest {

    @Test public void theThrottleIsCalledOutAndAsksForAWait() {
        ScanError.Explanation explanation = ScanError.explain(ScanError.SCANNING_TOO_FREQUENTLY);
        assertTrue(explanation.throttled);
        assertTrue(explanation.message.contains("Wait 30 seconds"));
    }

    @Test public void otherCodesGiveConcreteAdviceWithoutBlamingTheThrottle() {
        assertTrue(ScanError.explain(ScanError.ALREADY_STARTED).message.contains("already running"));
        assertTrue(ScanError.explain(ScanError.APPLICATION_REGISTRATION_FAILED).message.contains("Switch Bluetooth off and on"));
        assertTrue(ScanError.explain(ScanError.FEATURE_UNSUPPORTED).message.contains("not supported"));
        assertFalse(ScanError.explain(ScanError.INTERNAL_ERROR).throttled);
    }

    @Test public void anUnknownCodeStillNamesTheNumber() {
        assertTrue(ScanError.explain(99).message.contains("99"));
    }
}
