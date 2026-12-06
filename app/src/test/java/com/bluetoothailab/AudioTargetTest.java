package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AudioTargetTest {

    private static final int HEADPHONES = 0x0418;
    private static final int HEADSET = 0x0414;
    private static final int SPEAKER = 0x0404;
    private static final String A2DP_SINK = "0000110b-0000-1000-8000-00805f9b34fb";
    private static final String HEART_RATE = "0000180d-0000-1000-8000-00805f9b34fb";

    @Test
    public void theBluetoothClassIdentifiesHeadphonesAndSpeakers() {
        assertTrue(AudioTarget.looksLikeAudio(AudioTarget.AUDIO_MAJOR, HEADPHONES, ""));
        assertTrue(AudioTarget.looksLikeAudio(AudioTarget.AUDIO_MAJOR, SPEAKER, ""));
        assertEquals("headphones", AudioTarget.label(AudioTarget.AUDIO_MAJOR, HEADPHONES));
        assertEquals("headset", AudioTarget.label(AudioTarget.AUDIO_MAJOR, HEADSET));
        assertEquals("speaker", AudioTarget.label(AudioTarget.AUDIO_MAJOR, SPEAKER));
    }

    @Test
    public void anAdvertisedAudioProfileIsEnoughWithoutAClass() {
        assertTrue(AudioTarget.looksLikeAudio(0, 0, A2DP_SINK));
        assertTrue(AudioTarget.serviceLooksLikeAudio(A2DP_SINK + ", " + HEART_RATE));
    }

    @Test
    public void unrelatedDevicesAreNotPlaybackTargets() {
        assertFalse(AudioTarget.looksLikeAudio(0, 0, ""));
        assertFalse(AudioTarget.looksLikeAudio(0, 0, null));
        assertFalse(AudioTarget.looksLikeAudio(0, 0, HEART_RATE));
        assertFalse(AudioTarget.looksLikeAudio(0x02, 0x0200, ""));
        assertEquals("device", AudioTarget.label(0, 0));
    }

    @Test
    public void unknownAudioDevicesStillGetAUsefulLabel() {
        assertEquals("audio device", AudioTarget.label(AudioTarget.AUDIO_MAJOR, 0x0410));
    }
}
