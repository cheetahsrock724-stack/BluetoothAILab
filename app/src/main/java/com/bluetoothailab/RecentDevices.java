package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;

/**
 * Small, private, opt-in list of devices seen recently, so a known peripheral can be found again
 * without rescanning after the app process was closed.
 *
 * <p>Stored by the app as one escaped line per device. Plain Java so the escaping, dedupe and cap
 * are unit tested: a device name can contain a tab or newline (it came from a broadcaster), and a
 * corrupt line must be skipped rather than crash the screen.
 */
public final class RecentDevices {

    /** Older entries are dropped once this many are stored. */
    public static final int MAX = 20;

    /** One remembered observation. {@code bond} uses the values in {@link BondState}. */
    public static final class Entry {
        public final String name;
        public final String address;
        public final String source;
        public final int rssi;
        public final long lastSeen;
        public final int bond;

        public Entry(String name, String address, String source, int rssi, long lastSeen, int bond) {
            this.name = name == null ? "" : name;
            this.address = address == null ? "" : address;
            this.source = source == null ? "" : source;
            this.rssi = rssi;
            this.lastSeen = lastSeen;
            this.bond = bond;
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    /** Adds or refreshes one device: newest first, one row per address, capped at {@link #MAX}. */
    public void add(Entry entry) {
        if (entry == null || entry.address.trim().isEmpty()) {
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).address.equalsIgnoreCase(entry.address)) {
                entries.remove(i);
                break;
            }
        }
        entries.add(0, entry);
        while (entries.size() > MAX) {
            entries.remove(entries.size() - 1);
        }
    }

    public List<Entry> entries() {
        return new ArrayList<>(entries);
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public void clear() {
        entries.clear();
    }

    /** The whole list as one string; an empty list encodes as the empty string. */
    public String encode() {
        StringBuilder out = new StringBuilder();
        for (Entry entry : entries) {
            out.append(escape(entry.address)).append('\t')
                    .append(escape(entry.name)).append('\t')
                    .append(escape(entry.source)).append('\t')
                    .append(entry.rssi).append('\t')
                    .append(entry.lastSeen).append('\t')
                    .append(entry.bond).append('\n');
        }
        return out.toString();
    }

    /** Reads back what {@link #encode()} wrote, keeping the valid lines and skipping anything else. */
    public static RecentDevices decode(String stored) {
        RecentDevices devices = new RecentDevices();
        if (stored == null || stored.isEmpty()) {
            return devices;
        }
        for (String line : stored.split("\n", -1)) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            if (parts.length != 6) {
                continue;
            }
            try {
                devices.entries.add(new Entry(unescape(parts[1]), unescape(parts[0]), unescape(parts[2]),
                        Integer.parseInt(parts[3]), Long.parseLong(parts[4]), Integer.parseInt(parts[5])));
            } catch (NumberFormatException ignored) {
                // A truncated or hand-edited line is not a device; keep the rest.
            }
        }
        return devices;
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\') {
                out.append("\\\\");
            } else if (c == '\t') {
                out.append("\\t");
            } else if (c == '\n') {
                out.append("\\n");
            } else if (c == '\r') {
                out.append("\\r");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    static String unescape(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\' || i + 1 >= value.length()) {
                out.append(c);
                continue;
            }
            char next = value.charAt(++i);
            if (next == 't') {
                out.append('\t');
            } else if (next == 'n') {
                out.append('\n');
            } else if (next == 'r') {
                out.append('\r');
            } else {
                out.append(next);
            }
        }
        return out.toString();
    }
}
