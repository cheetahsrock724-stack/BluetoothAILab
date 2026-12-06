package com.bluetoothailab;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ToneReportTest {

    @Test public void anAudioTrackFailureIsNotASpeakerRoute() {
        String failure = ToneReport.failure("AudioTrack write returned 0 of 139356 samples");
        assertTrue(failure.startsWith("test tone failed"));
        assertTrue(failure.contains("AudioTrack write"));
        assertTrue(ToneReport.failed(failure));
    }

    @Test public void aRealSpeakerRouteIsNotAFailure() {
        assertFalse(ToneReport.failed("this phone's speaker"));
        assertFalse(ToneReport.failed("BtAILab Buds · Bluetooth media (A2DP)"));
        assertFalse(ToneReport.failed("a test tone is already playing"));
    }

    @Test public void aToneRunExceptionIsAFailure() {
        assertTrue(ToneReport.failed("test tone could not start · IllegalStateException"));
    }
}
