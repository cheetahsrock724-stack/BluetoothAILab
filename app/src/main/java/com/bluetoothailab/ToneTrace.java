package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;

/** Plain-text record of the outputs and attempts behind one test-tone result. */
final class ToneTrace {

    private final List<String> outputs = new ArrayList<>();
    private final List<String> attempts = new ArrayList<>();
    private String finalRoute = "";

    static ToneTrace empty() {
        return new ToneTrace();
    }

    void output(String label, Boolean preferredAccepted) {
        String status = preferredAccepted == null ? "preferred not tested"
                : preferredAccepted ? "preferred accepted" : "preferred rejected";
        outputs.add("• " + label + " · " + status);
    }

    void attempt(String label, String result) {
        attempts.add("• " + label + " → " + result);
    }

    void finalRoute(String route) {
        finalRoute = route == null ? "" : route;
    }

    String finalRoute() {
        return finalRoute;
    }

    void note(String message) {
        outputs.add("• " + message);
    }

    boolean isEmpty() {
        return outputs.isEmpty() && attempts.isEmpty() && finalRoute.isEmpty();
    }

    String format() {
        if (isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        text.append("Bluetooth outputs:");
        if (outputs.isEmpty()) {
            text.append("\n• none reported");
        } else {
            for (String line : outputs) {
                text.append('\n').append(line);
            }
        }
        text.append("\n\nAttempts:");
        if (attempts.isEmpty()) {
            text.append("\n• none");
        } else {
            for (String line : attempts) {
                text.append('\n').append(line);
            }
        }
        if (!finalRoute.isEmpty()) {
            text.append("\n\nFinal: ").append(finalRoute);
        }
        return text.toString();
    }
}
