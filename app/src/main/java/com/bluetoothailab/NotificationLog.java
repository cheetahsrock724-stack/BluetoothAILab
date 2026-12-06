package com.bluetoothailab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Bounded history of characteristic notifications and indications for the current session.
 *
 * <p>Plain Java so the ordering, copying and cap can be unit tested on the JVM; the app adds every
 * value the session reports and feeds the same list into the exports.
 */
public final class NotificationLog {

    /** Keeps a long-running subscription from growing the session without limit. */
    public static final int MAX_ENTRIES = 200;

    public static final class Entry {
        public final long at;
        public final String characteristicUuid;
        public final byte[] value;
        public final boolean indication;

        Entry(long at, String characteristicUuid, byte[] value, boolean indication) {
            this.at = at;
            this.characteristicUuid = characteristicUuid;
            this.value = value;
            this.indication = indication;
        }

        public String type() {
            return indication ? "indicate" : "notify";
        }
    }

    private final ArrayDeque<Entry> entries = new ArrayDeque<>();

    /** Appends one value, copying it, and drops the oldest entry once the cap is reached. */
    public void add(long at, String characteristicUuid, byte[] value, boolean indication) {
        if (value == null) {
            return;
        }
        entries.addLast(new Entry(at, characteristicUuid, value.clone(), indication));
        while (entries.size() > MAX_ENTRIES) {
            entries.removeFirst();
        }
    }

    /** Oldest first, so a caller that wants newest first can walk the list backwards. */
    public List<Entry> entries() {
        return new ArrayList<>(entries);
    }

    /** The newest entry, or null when nothing has arrived; avoids copying the whole history per value. */
    public Entry latest() {
        return entries.peekLast();
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
    }

    /** Uppercase hex with a space between bytes, the same shape the activity log uses. */
    public static String hex(byte[] value) {
        if (value == null) {
            return "(no value)";
        }
        StringBuilder out = new StringBuilder();
        for (byte b : value) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(String.format(java.util.Locale.US, "%02X", b));
        }
        return out.toString();
    }

    /** The value as text when every byte prints, otherwise null. */
    public static String text(byte[] value) {
        if (value == null || value.length == 0) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        for (byte b : value) {
            int c = b & 0xff;
            if (c < 0x20 || c > 0x7e) {
                return null;
            }
            out.append((char) c);
        }
        return out.toString();
    }
}
