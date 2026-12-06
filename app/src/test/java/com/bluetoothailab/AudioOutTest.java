package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.media.AudioDeviceInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;

import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class AudioOutTest {

    /** Media, SCO and the speaker fallback all fail; the result must not claim a speaker route. */
    @Test
    public void everyAudioTrackAttemptFailsAsToneFailureNotSpeaker() {
        final AudioDeviceInfo fakeOutput = Shadow.newInstanceOf(AudioDeviceInfo.class);
        final AtomicInteger attempts = new AtomicInteger();
        AudioOut.TrackFactory factory = new AudioOut.TrackFactory() {
            @Override public AudioOut.Track create(int usage, int bufferBytes) {
                attempts.incrementAndGet();
                throw new IllegalStateException("no audio output");
            }
        };
        AudioOut.RouteProvider routes = new AudioOut.RouteProvider() {
            @Override public AudioDeviceInfo media(String address) {
                return fakeOutput;
            }

            @Override public AudioDeviceInfo sco(String address) {
                return fakeOutput;
            }

            @Override public boolean startSco(AudioDeviceInfo sco, int previousMode) {
                return true;
            }

            @Override public void stopSco(int previousMode) {
            }
        };

        AudioOut audioOut = new AudioOut(null, factory, routes);
        String result = audioOut.routeReport(null, "AA:BB:CC:DD:EE:FF");

        assertEquals("media, SCO and fallback must each be attempted", 3, attempts.get());
        assertTrue(result, ToneReport.failed(result));
        assertTrue(result, result.startsWith("test tone failed"));
        assertFalse(result, result.contains("this phone's speaker"));
    }
}
