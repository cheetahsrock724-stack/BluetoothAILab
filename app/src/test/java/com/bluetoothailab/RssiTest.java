package com.bluetoothailab;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RssiTest {

    @Test public void aMissingRssiExtraIsNotAWeakSignal() {
        assertEquals(0, Rssi.of(Short.MIN_VALUE));
        assertEquals(0, Rssi.of(Integer.MIN_VALUE));
    }

    @Test public void reportedValuesAreKept() {
        assertEquals(-54, Rssi.of(-54));
        assertEquals(-127, Rssi.of(-127));
        assertEquals(0, Rssi.of(0));
    }

    @Test public void impossibleValuesBecomeUnknown() {
        assertEquals(0, Rssi.of(-128));
        assertEquals(0, Rssi.of(12));
        assertEquals(0, Rssi.of(127));
    }
}
