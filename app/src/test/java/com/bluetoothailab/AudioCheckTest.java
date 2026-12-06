package com.bluetoothailab;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AudioCheckTest {

    @Test public void speakerRouteWithMusicConnectedIsReportedPlainly() {
        String text = AudioCheck.of(true, "BtAILab Buds · Bluetooth media (A2DP)", true,
                AudioRoute.BUILTIN_SPEAKER, "this phone's speaker").summary();
        assertTrue(text, text.contains("Media audio: ON — BtAILab Buds · music mode (A2DP)"));
        assertTrue(text, text.contains("Earbuds for music: YES — BtAILab Buds · music mode (A2DP)"));
        assertTrue(text, text.contains("Phone speaker selected: YES"));
        assertTrue(text, text.contains("silent route probe"));
    }

    @Test public void noMusicConnectionAndHeadsetRouteAreReported() {
        String text = AudioCheck.of(false, "", true, AudioRoute.BLUETOOTH_A2DP,
                "BtAILab Buds · Bluetooth media (A2DP)").summary();
        assertTrue(text, text.contains("Media audio: OFF"));
        assertTrue(text, text.contains("Earbuds for music: NO"));
        assertTrue(text, text.contains("Phone speaker selected: NO — Android is using BtAILab Buds · music mode (A2DP)."));
    }

    @Test public void unknownRouteDoesNotClaimSpeaker() {
        String text = AudioCheck.of(true, "Buds", false, 0, "").summary();
        assertTrue(text, text.contains("Phone speaker selected: UNKNOWN"));
    }

    @Test public void busyAndErrorChecksSaySo() {
        assertTrue(AudioCheck.busy().summary().contains("already running"));
        assertTrue(AudioCheck.error("Bluetooth permission is not granted").summary()
                .contains("Could not check audio: Bluetooth permission is not granted"));
    }
}
