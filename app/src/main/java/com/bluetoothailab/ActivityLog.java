package com.bluetoothailab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Bounded, already-timestamped activity log for the current session.
 *
 * <p>Plain Java so the cap and ordering can be unit tested on the JVM; the app appends one line per
 * event and feeds the same list into the exports. A characteristic that streams values logs several
 * lines a second, so only the newest {@link #MAX_ENTRIES} are kept.
 */
public final class ActivityLog {

    /** Roughly a few minutes of a streaming session, without growing the app's memory without bound. */
    public static final int MAX_ENTRIES = 300;

    private final ArrayDeque<String> entries = new ArrayDeque<>();

    /** Appends one line and drops the oldest once the cap is reached. */
    public void add(String line) {
        if (line == null) {
            return;
        }
        entries.addLast(line);
        while (entries.size() > MAX_ENTRIES) {
            entries.removeFirst();
        }
    }

    /** Oldest first, so a caller that wants newest first can walk the list backwards. */
    public List<String> entries() {
        return new ArrayList<>(entries);
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
    }
}
