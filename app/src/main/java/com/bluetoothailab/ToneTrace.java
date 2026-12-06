package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;

/** Plain-language record of the outputs and attempts behind one test-tone result. */
final class ToneTrace {

    private static final class Output {
        final String label;
        final Boolean accepted;

        Output(String label, Boolean accepted) {
            this.label = label;
            this.accepted = accepted;
        }
    }

    private final List<Output> outputs = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private final List<String> attempts = new ArrayList<>();
    private String finalRoute = "";

    static ToneTrace empty() {
        return new ToneTrace();
    }

    void output(String label, Boolean preferredAccepted) {
        outputs.add(new Output(label, preferredAccepted));
    }

    void note(String message) {
        notes.add(message);
    }

    void attempt(String label, String result) {
        attempts.add("• " + plain(label) + " → " + plain(result));
    }

    void finalRoute(String route) {
        finalRoute = route == null ? "" : route;
    }

    String finalRoute() {
        return finalRoute;
    }

    boolean isEmpty() {
        return outputs.isEmpty() && notes.isEmpty() && attempts.isEmpty() && finalRoute.isEmpty();
    }

    String format() {
        if (isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        text.append("Bluetooth devices Android sees:");
        if (outputs.isEmpty() && notes.isEmpty()) {
            text.append("\n• none reported");
        }
        for (Output output : outputs) {
            text.append("\n• ").append(plain(output.label));
            text.append("\n  App request: ")
                    .append(output.accepted == null ? "not tested"
                            : output.accepted ? "accepted" : "rejected");
        }
        for (String note : notes) {
            text.append("\n• ").append(plain(note));
        }

        text.append("\n\nAttempts, in order:");
        if (attempts.isEmpty()) {
            text.append("\n• none");
        } else {
            for (String line : attempts) {
                text.append('\n').append(line);
            }
        }
        if (!finalRoute.isEmpty()) {
            text.append("\n\nFinal: ").append(plain(finalRoute));
        }
        text.append("\n\nWhat this means:");
        text.append("\n• Accepted: Android agreed to try that device. It does not prove the sound went there.");
        text.append("\n• Rejected: Android refused the app's request for that device.");
        text.append("\n• Each attempt is one try; the arrow shows where Android actually sent it.");
        text.append("\n• Final is the route you heard.");
        return text.toString();
    }

    private static String plain(String text) {
        if (text == null) {
            return "";
        }
        return text
                .replace("Bluetooth media (A2DP)", "music mode (A2DP)")
                .replace("Bluetooth call audio (SCO)", "call mode (SCO)")
                .replace("this phone's speaker", "phone speaker")
                .replace("audio output · route not reported", "Android did not say the route")
                .replace("failed · ", "failed: ");
    }
}
