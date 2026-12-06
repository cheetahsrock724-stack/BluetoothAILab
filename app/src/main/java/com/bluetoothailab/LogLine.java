package com.bluetoothailab;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits one activity-log entry into its timestamp and its message.
 *
 * <p>The log is written as "HH:mm:ss  text". Showing the stamp in the accent face and the message
 * in the body face makes a long session readable at a glance, and an entry written without a stamp
 * still shows its whole text instead of losing the first word.
 */
public final class LogLine {

    private static final Pattern STAMP = Pattern.compile("^(\\d{2}:\\d{2}:\\d{2}) {1,2}(.*)$",
            Pattern.DOTALL);

    private LogLine() {
    }

    /** The "HH:mm:ss" stamp, or an empty string when the entry has none. */
    public static String time(String entry) {
        Matcher matcher = entry == null ? null : STAMP.matcher(entry);
        return matcher != null && matcher.matches() ? matcher.group(1) : "";
    }

    /** The message with the stamp removed when there is one. */
    public static String body(String entry) {
        if (entry == null) {
            return "";
        }
        Matcher matcher = STAMP.matcher(entry);
        return matcher.matches() ? matcher.group(2) : entry;
    }
}
