package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TargetBriefTest {

    @Test
    public void theBriefNamesTheTargetAndWhatTheRunWillDo() {
        String brief = TargetBrief.acquired("BluetoothAILab-ESP32", "A4:CF:12:34:56:78", "BLE", -52);

        assertEquals("TARGET ACQUIRED\nBluetoothAILab-ESP32 · A4:CF:12:34:56:78\nBLE · -52 dBm\n"
                + "HACK DEVICE connects, enumerates every service and characteristic, and reads each"
                + " characteristic that exposes READ.", brief);
    }

    @Test
    public void anUnnamedDeviceIsStillIdentifiedByItsAddress() {
        String brief = TargetBrief.acquired("  ", "AA:BB:CC:DD:EE:FF", "BLE", -80);

        assertTrue(brief.contains("(unnamed device) · AA:BB:CC:DD:EE:FF"));
        assertTrue(brief.contains("BLE · -80 dBm"));
    }

    @Test
    public void aMissingSignalIsSaidRatherThanShownAsZero() {
        String brief = TargetBrief.acquired(null, "AA:BB", "PAIRED", 0);

        assertTrue(brief.contains("(unnamed device) · AA:BB"));
        assertTrue(brief.contains("PAIRED · signal not reported"));
        assertTrue(!brief.contains("0 dBm"));
    }

    @Test
    public void theSurfaceCountsEveryLevel() {
        assertEquals("SURFACE: 3 service(s) · 11 characteristic(s) · 4 readable.",
                TargetBrief.surface(3, 11, 4));
    }

    @Test
    public void aRunReportsHowManyReadableValuesCameBack() {
        assertEquals("RUN COMPLETE: 3 of 4 readable value(s) returned.", TargetBrief.finished(4, 3));
        assertEquals("RUN COMPLETE: 4 of 4 readable value(s) returned.", TargetBrief.finished(4, 4));
    }

    @Test
    public void aDeviceWithNothingReadableSaysSoInsteadOfClaimingSuccess() {
        assertEquals("RUN COMPLETE: nothing here exposes READ; only the surface was mapped.",
                TargetBrief.finished(0, 0));
    }
}
