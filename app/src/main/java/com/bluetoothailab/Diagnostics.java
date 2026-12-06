package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the text of a diagnostic report from labelled facts the Activity gathers at runtime.
 *
 * <p>Plain Java so ordering, escaping and empty values are unit tested on the JVM. A report is
 * meant to be pasted into a message or saved as a text file, so it has a fixed header, one
 * "label: value" line per fact, and continuation lines indented under their label. Nothing here
 * touches Android: the Activity supplies the facts it can actually observe.
 */
public final class Diagnostics {

    public static final String TITLE = "BLUETOOTH AI LAB · DIAGNOSTIC REPORT";

    /** One observation: a short label and everything known about it. */
    public static final class Fact {
        public final String label;
        public final String value;

        public Fact(String label, String value) {
            this.label = label;
            this.value = value;
        }
    }

    private Diagnostics() {
    }

    /** A fact whose value may be null, so a missing observation reads as "not available". */
    public static Fact fact(String label, Object value) {
        return new Fact(label, value == null ? "not available" : String.valueOf(value));
    }

    /** The whole report: title, app build, generation time, then the facts in the order given. */
    public static String report(String appVersion, String generatedAt, List<Fact> facts) {
        StringBuilder out = new StringBuilder();
        out.append(TITLE).append('\n');
        out.append("Generated: ").append(clean(generatedAt, "unknown")).append('\n');
        out.append("App: ").append(clean(appVersion, "unknown")).append('\n');
        out.append("-----\n");
        for (Fact fact : nonNull(facts)) {
            if (fact == null || fact.label == null || fact.label.trim().isEmpty()) {
                continue;
            }
            String value = clean(fact.value, "(none)");
            out.append(fact.label.trim()).append(": ");
            String[] lines = value.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                if (i > 0) {
                    out.append("\n  ");
                }
                out.append(lines[i]);
            }
            out.append('\n');
        }
        out.append("-----\nEnd of report.\n");
        return out.toString();
    }

    private static List<Fact> nonNull(List<Fact> facts) {
        return facts == null ? new ArrayList<>() : facts;
    }

    /** Normalises line endings, trims the ends and substitutes a placeholder for an empty value. */
    static String clean(String value, String placeholder) {
        if (value == null) {
            return placeholder;
        }
        String normalised = value.replace("\r\n", "\n").replace('\r', '\n').trim();
        return normalised.isEmpty() ? placeholder : normalised;
    }
}
