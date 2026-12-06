package com.bluetoothailab;

import java.util.Locale;

/** Recognises a request to start the assistant's authorized, read-only GATT pass. */
final class AssistantIntent {

    private static final String[] HACK_TERMS = {
            "hack this", "hack the device", "hack it", "run hack", "run the hack",
            "exploit", "attack this", "attack the device", "pwn", "take over",
            "takeover", "penetrate", "breach", "hackear", "explotar", "atacar"
    };

    private AssistantIntent() {
    }

    static boolean wantsHack(String query) {
        if (query == null) {
            return false;
        }
        String lower = query.toLowerCase(Locale.US);
        if (lower.contains("result") || lower.contains("explain") || lower.contains("how ")) {
            return false;
        }
        for (String term : HACK_TERMS) {
            if (lower.contains(term)) {
                return true;
            }
        }
        return false;
    }
}
