package com.bluetoothailab;

/**
 * Renders the test jingle as PCM: a short rising then falling arpeggio with an attack/release
 * envelope on every note so the speaker does not click. Plain Java, so the waveform can be checked
 * on the JVM; the Android side only hands the samples to an AudioTrack.
 */
public final class TonePlayer {

    public static final int SAMPLE_RATE = 44100;
    private static final int[] NOTES = {523, 659, 784, 1047, 784, 659, 523};
    private static final int NOTE_MS = 150;
    private static final int GAP_MS = 40;
    private static final double AMPLITUDE = 0.32;
    private static final int ATTACK_MS = 6;
    private static final int RELEASE_MS = 24;

    private TonePlayer() {
    }

    public static short[] render() {
        return render(SAMPLE_RATE);
    }

    /** The full waveform: one note per entry, then a silent gap, so each note is audible apart. */
    static short[] render(int sampleRate) {
        int noteLen = sampleRate * NOTE_MS / 1000;
        int gapLen = sampleRate * GAP_MS / 1000;
        short[] out = new short[NOTES.length * (noteLen + gapLen)];
        for (int n = 0; n < NOTES.length; n++) {
            int start = n * (noteLen + gapLen);
            for (int i = 0; i < noteLen; i++) {
                double envelope = Math.min(1, i / (sampleRate * (double) ATTACK_MS / 1000))
                        * Math.min(1, (noteLen - i) / (sampleRate * (double) RELEASE_MS / 1000));
                double sample = Math.sin(2 * Math.PI * NOTES[n] * i / (double) sampleRate) * AMPLITUDE * envelope;
                out[start + i] = (short) Math.round(sample * Short.MAX_VALUE);
            }
        }
        return out;
    }

    public static int durationMs() {
        return NOTES.length * (NOTE_MS + GAP_MS);
    }
}
