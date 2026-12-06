package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TonePlayerTest {

    @Test
    public void theWaveformIsAsLongAsTheAdvertisedDuration() {
        short[] samples = TonePlayer.render();

        assertEquals(TonePlayer.durationMs() * TonePlayer.SAMPLE_RATE / 1000, samples.length);
    }

    @Test
    public void everyNoteStartsAndEndsSilentSoThereIsNoClick() {
        short[] samples = TonePlayer.render();

        assertTrue(Math.abs(samples[0]) < 200);
        assertTrue(Math.abs(samples[samples.length - 1]) < 200);
    }

    @Test
    public void theNotesAreAudibleButNeverClip() {
        short[] samples = TonePlayer.render();

        int peak = 0;
        for (short s : samples) {
            peak = Math.max(peak, Math.abs(s));
        }
        assertTrue("peak " + peak, peak > 2000);
        assertTrue("peak " + peak, peak <= (int) (0.33 * Short.MAX_VALUE));
    }

    @Test
    public void theGapBetweenNotesIsSilent() {
        short[] samples = TonePlayer.render();
        int noteLen = TonePlayer.SAMPLE_RATE * 150 / 1000;

        for (int i = noteLen; i < noteLen + TonePlayer.SAMPLE_RATE * 40 / 1000; i++) {
            assertEquals("gap sample " + i, 0, samples[i]);
        }
    }
}
