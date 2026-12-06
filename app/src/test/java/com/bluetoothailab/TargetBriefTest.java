package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TargetBriefTest {

    @Test
    public void theBriefNamesTheTargetAndWhatTheRunWillDo() {
        String brief = TargetBrief.acquired("BluetoothAILab-ESP32", "A4:CF:12:34:56:78", "BLE", -52);

        assertEquals("TARGET ACQUIRED\nBluetoothAILab-ESP32 · A4:CF:12:34:56:78\nBLE · -52 dBm\n"
                + "The authorized pass connects, enumerates every service and characteristic, and reads"
                + " each characteristic that exposes READ.", brief);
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
    public void aClassicSelectionSaysTheRunIsBleOnly() {
        String brief = TargetBrief.acquired("Headset", "11:22:33:44:55:66", "PAIRED", 0);

        assertTrue(brief.contains("The authorized pass is BLE-only"));
        assertTrue(brief.contains("this selection came from PAIRED"));
        assertTrue("a Classic selection must not promise a GATT run", !brief.contains("exposes READ."));
    }

    @Test
    public void aBleSelectionStillPromisesTheRun() {
        String brief = TargetBrief.acquired("ESP32", "AA", "BLE", -40);

        assertTrue(brief.contains("exposes READ."));
        assertTrue(!brief.contains("BLE-only"));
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
