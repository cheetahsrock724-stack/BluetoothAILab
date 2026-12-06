package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Numeric view of a notification stream, for the Inspector's trend line and a stream-only CSV.
 *
 * <p>A value of 1, 2 or 4 bytes is read as an unsigned little-endian number, which is how the
 * common sensor characteristics (battery level, heart rate, temperature, counters) encode their
 * reading. Longer payloads are not guessed at and simply produce no point. The chart and the export
 * stay honest about that: a gap means "not a simple number", not zero.
 */
public final class NotificationStream {

    /** One numeric sample at the time Android delivered it. */
    public static final class Point {
        public final long at;
        public final double value;

        Point(long at, double value) {
            this.at = at;
            this.value = value;
        }
    }

    private NotificationStream() {
    }

    /** The numeric samples for one characteristic, oldest first. */
    public static List<Point> points(List<NotificationLog.Entry> entries, String characteristicUuid) {
        List<Point> points = new ArrayList<>();
        if (entries == null || characteristicUuid == null) {
            return points;
        }
        for (NotificationLog.Entry entry : entries) {
            if (!characteristicUuid.equals(entry.characteristicUuid)) {
                continue;
            }
            Double value = numeric(entry.value);
            if (value != null) {
                points.add(new Point(entry.at, value));
            }
        }
        return points;
    }

    /** The unsigned little-endian reading of a 1, 2 or 4-byte value, or null for anything else. */
    public static Double numeric(byte[] value) {
        if (value == null) {
            return null;
        }
        if (value.length == 1) {
            return (double) (value[0] & 0xff);
        }
        if (value.length == 2) {
            return (double) ((value[0] & 0xff) | ((value[1] & 0xff) << 8));
        }
        if (value.length == 4) {
            long raw = (value[0] & 0xffL) | ((value[1] & 0xffL) << 8)
                    | ((value[2] & 0xffL) << 16) | ((value[3] & 0xffL) << 24);
            return (double) raw;
        }
        return null;
    }

    /** One line for the Inspector: count and range, or why there is nothing to draw. */
    public static String summary(List<NotificationLog.Entry> entries, String characteristicUuid) {
        List<Point> points = points(entries, characteristicUuid);
        if (points.isEmpty()) {
            return "No numeric values yet; 1, 2 and 4-byte readings are charted.";
        }
        double min = points.get(0).value;
        double max = min;
        for (Point point : points) {
            min = Math.min(min, point.value);
            max = Math.max(max, point.value);
        }
        return points.size() + " numeric value" + (points.size() == 1 ? "" : "s")
                + " · min " + format(min) + " · max " + format(max)
                + " · latest " + format(points.get(points.size() - 1).value);
    }

    /**
     * A stream-only CSV: one row per notification, with the numeric reading when there is one.
     * Values are escaped by the same rules as the session export, so a device name cannot become a
     * spreadsheet formula.
     */
    public static String csv(List<NotificationLog.Entry> entries, String deviceName, String deviceAddress) {
        StringBuilder out = new StringBuilder(
                "time,device,address,type,characteristic,length,value_hex,numeric\n");
        if (entries == null) {
            return out.toString();
        }
        for (NotificationLog.Entry entry : entries) {
            Double numeric = numeric(entry.value);
            out.append(SessionExport.csvCell(SessionExport.iso(entry.at))).append(',')
                    .append(SessionExport.csvCell(deviceName)).append(',')
                    .append(SessionExport.csvCell(deviceAddress)).append(',')
                    .append(SessionExport.csvCell(entry.type())).append(',')
                    .append(SessionExport.csvCell(entry.characteristicUuid)).append(',')
                    .append(entry.value == null ? 0 : entry.value.length).append(',')
                    .append(SessionExport.csvCell(NotificationLog.hex(entry.value))).append(',')
                    .append(numeric == null ? "" : format(numeric)).append('\n');
        }
        return out.toString();
    }

    private static String format(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.US, "%.2f", value);
    }
}
