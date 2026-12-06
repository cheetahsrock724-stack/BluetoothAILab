package com.bluetoothailab;

/** Classifies the test-tone result so a failed AudioTrack is never shown as a speaker route. */
final class ToneReport {

    private static final String FAILED = "test tone failed";
    private static final String COULD_NOT_START = "test tone could not start";

    private ToneReport() {
    }

    static String failure(String detail) {
        String reason = detail == null || detail.trim().isEmpty() ? "no audio output accepted playback" : detail;
        return FAILED + " · " + reason;
    }

    static boolean failed(String result) {
        return result != null && (result.startsWith(FAILED) || result.startsWith(COULD_NOT_START));
    }
}
