package com.bluetoothailab;

import java.util.List;

/**
 * A compact, text-only trend line for numeric notification values.
 *
 * <p>A custom charting View would need its own measuring, drawing and accessibility; a row of
 * block characters uses the same monospace face as the rest of the app's data, scales with the
 * font, and can be copied into a report. Values are normalised against the visible window, so a
 * flat stream shows a mid-height line instead of dividing by zero.
 */
public final class Sparkline {

    private static final String LEVELS = "▁▂▃▄▅▆▇█";

    private Sparkline() {
    }

    /** The newest {@code width} points as block characters; empty input gives an empty string. */
    public static String of(List<NotificationStream.Point> points, int width) {
        if (points == null || points.isEmpty() || width <= 0) {
            return "";
        }
        int from = Math.max(0, points.size() - width);
        double min = points.get(from).value;
        double max = min;
        for (int i = from; i < points.size(); i++) {
            min = Math.min(min, points.get(i).value);
            max = Math.max(max, points.get(i).value);
        }
        StringBuilder out = new StringBuilder(points.size() - from);
        for (int i = from; i < points.size(); i++) {
            if (max == min) {
                out.append(LEVELS.charAt(LEVELS.length() / 2));
            } else {
                double ratio = (points.get(i).value - min) / (max - min);
                int level = (int) Math.round(ratio * (LEVELS.length() - 1));
                out.append(LEVELS.charAt(Math.max(0, Math.min(LEVELS.length() - 1, level))));
            }
        }
        return out.toString();
    }
}
