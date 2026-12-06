package com.bluetoothailab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Arrival-rate statistics for a session's notification stream: how many values arrived, over what
 * span, how fast, and how regular the spacing between them was.
 *
 * <p>Plain Java so the arithmetic and its formatting can be tested on the JVM. Entries are sorted by
 * timestamp first, so a list that arrives out of order still gives non-negative intervals. Intervals
 * are measured between consecutive values, which means N values have N-1 intervals: a single value
 * has no interval at all rather than a made-up zero, and two values sharing a timestamp give a
 * zero-length span, where the rate is reported as zero instead of dividing by it.
 */
public final class NotificationStats {

    private final int count;
    private final long spanMillis;
    private final long minIntervalMillis;
    private final long maxIntervalMillis;
    private final double medianIntervalMillis;
    private final double valuesPerSecond;
    private final Map<String, Integer> byCharacteristic;

    private NotificationStats(int count, long spanMillis, long minIntervalMillis, long maxIntervalMillis,
                              double medianIntervalMillis, double valuesPerSecond,
                              Map<String, Integer> byCharacteristic) {
        this.count = count;
        this.spanMillis = spanMillis;
        this.minIntervalMillis = minIntervalMillis;
        this.maxIntervalMillis = maxIntervalMillis;
        this.medianIntervalMillis = medianIntervalMillis;
        this.valuesPerSecond = valuesPerSecond;
        this.byCharacteristic = byCharacteristic;
    }

    public static NotificationStats of(List<NotificationLog.Entry> entries) {
        List<NotificationLog.Entry> ordered = new ArrayList<>();
        if (entries != null) {
            ordered.addAll(entries);
        }
        Collections.sort(ordered, new Comparator<NotificationLog.Entry>() {
            @Override
            public int compare(NotificationLog.Entry a, NotificationLog.Entry b) {
                return a.at < b.at ? -1 : a.at > b.at ? 1 : 0;
            }
        });
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (NotificationLog.Entry e : ordered) {
            Integer seen = counts.get(e.characteristicUuid);
            counts.put(e.characteristicUuid, seen == null ? 1 : seen + 1);
        }
        if (ordered.isEmpty()) {
            return new NotificationStats(0, 0, 0, 0, 0, 0, counts);
        }
        long first = ordered.get(0).at;
        long span = ordered.get(ordered.size() - 1).at - first;
        if (ordered.size() == 1) {
            return new NotificationStats(1, 0, 0, 0, 0, 0, counts);
        }
        long[] gaps = new long[ordered.size() - 1];
        long min = Long.MAX_VALUE;
        long max = Long.MIN_VALUE;
        for (int i = 0; i < gaps.length; i++) {
            gaps[i] = ordered.get(i + 1).at - ordered.get(i).at;
            min = Math.min(min, gaps[i]);
            max = Math.max(max, gaps[i]);
        }
        java.util.Arrays.sort(gaps);
        int middle = gaps.length / 2;
        double median = gaps.length % 2 == 1
                ? gaps[middle]
                : (gaps[middle - 1] + gaps[middle]) / 2.0;
        double rate = span > 0 ? ordered.size() * 1000.0 / span : 0;
        return new NotificationStats(ordered.size(), span, min, max, median, rate, counts);
    }

    public int count() {
        return count;
    }

    public long spanMillis() {
        return spanMillis;
    }

    public long minIntervalMillis() {
        return minIntervalMillis;
    }

    public long maxIntervalMillis() {
        return maxIntervalMillis;
    }

    public double medianIntervalMillis() {
        return medianIntervalMillis;
    }

    public double valuesPerSecond() {
        return valuesPerSecond;
    }

    /** Values per characteristic UUID, in the order each UUID first arrived. */
    public Map<String, Integer> byCharacteristic() {
        return new LinkedHashMap<>(byCharacteristic);
    }

    public boolean isEmpty() {
        return count == 0;
    }

    /** The localized Inspector line; the JSON export keeps the plain describe() above. */
    public String describe(android.content.Context context) {
        if (count == 0) {
            return context.getString(R.string.stats_empty);
        }
        if (count == 1) {
            return context.getString(R.string.stats_single);
        }
        return context.getString(R.string.stats_values, count, formatDuration(spanMillis),
                String.format(Locale.US, "%.2f", valuesPerSecond),
                formatDuration(minIntervalMillis), formatDuration(Math.round(medianIntervalMillis)),
                formatDuration(maxIntervalMillis));
    }

    /** One line for the Inspector and the session summary; the numbers match the JSON export. */
    public String describe() {
        if (count == 0) {
            return "No notification values yet.";
        }
        if (count == 1) {
            return "1 value · a single value has no interval to measure.";
        }
        return count + " values in " + formatDuration(spanMillis)
                + " · " + String.format(Locale.US, "%.2f", valuesPerSecond) + "/s"
                + " · intervals min " + formatDuration(minIntervalMillis)
                + " · median " + formatDuration(Math.round(medianIntervalMillis))
                + " · max " + formatDuration(maxIntervalMillis);
    }

    /** Milliseconds under a second, seconds under a minute, then minutes. */
    static String formatDuration(long millis) {
        if (millis < 1000) {
            return millis + " ms";
        }
        if (millis < 60000) {
            return String.format(Locale.US, "%.2f s", millis / 1000.0);
        }
        return String.format(Locale.US, "%.1f min", millis / 60000.0);
    }
}
