package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the dense values in a card - MAC addresses, full UUIDs, hex byte runs and 0x numbers - so
 * they can be drawn in monospace while the prose around them stays in the body face. Plain Java and
 * unit tested, because a wrong match would restyle ordinary words.
 */
public final class MonoText {

    private static final Pattern TOKEN = Pattern.compile(
            "\\b(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\\b"
            + "|\\b[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}\\b"
            + "|\\b[0-9A-F]{2}(?: [0-9A-F]{2})+\\b"
            + "|\\b0x[0-9A-Fa-f]+\\b");

    private MonoText() {
    }

    /** Start/end pairs, in order and non-overlapping, for the tokens a card should set in mono. */
    public static int[] ranges(String text) {
        if (text == null || text.isEmpty()) {
            return new int[0];
        }
        List<Integer> ranges = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(text);
        while (matcher.find()) {
            ranges.add(matcher.start());
            ranges.add(matcher.end());
        }
        int[] out = new int[ranges.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = ranges.get(i);
        }
        return out;
    }
}
