package com.bluetoothailab;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Connected-link RSSI samples for the current session: latest, min, max and average.
 *
 * <p>{@code readRemoteRssi} answers with one value at a time, so the app keeps the samples it has
 * actually observed. Values outside the Bluetooth range are ignored rather than corrupting the
 * statistics. Plain Java so the arithmetic is unit tested.
 */
public final class LinkQuality {

    /** Keeps a long inspection session from growing this unbounded. */
    public static final int MAX_SAMPLES = 120;

    private final List<Integer> samples = new ArrayList<>();

    public void add(int rssi) {
        if (rssi >= 0 || rssi < -127) {
            return;
        }
        samples.add(rssi);
        while (samples.size() > MAX_SAMPLES) {
            samples.remove(0);
        }
    }

    public int count() {
        return samples.size();
    }

    public boolean isEmpty() {
        return samples.isEmpty();
    }

    public int latest() {
        return samples.isEmpty() ? 0 : samples.get(samples.size() - 1);
    }

    public int min() {
        int min = 0;
        for (int value : samples) {
            min = Math.min(min, value);
        }
        return min;
    }

    public int max() {
        int max = -127;
        for (int value : samples) {
            max = Math.max(max, value);
        }
        return max;
    }

    public double average() {
        if (samples.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (int value : samples) {
            total += value;
        }
        return total / (double) samples.size();
    }

    public void clear() {
        samples.clear();
    }

    /** The same summary with Android resources, for the Inspector. */
    public String describe(Context context) {
        if (samples.isEmpty()) {
            return context.getString(R.string.link_empty);
        }
        return context.getString(R.string.link_stats, samples.size(), latest(), min(), max(),
                String.format(Locale.US, "%.1f", average()));
    }

    public String describe() {
        if (samples.isEmpty()) {
            return "No connected RSSI samples yet. SAMPLE RSSI reads the live link once.";
        }
        return samples.size() + " sample" + (samples.size() == 1 ? "" : "s")
                + " · latest " + latest() + " dBm"
                + " · min " + min() + " · max " + max()
                + " · avg " + String.format(Locale.US, "%.1f", average()) + " dBm";
    }
}
