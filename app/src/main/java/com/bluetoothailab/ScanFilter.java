package com.bluetoothailab;

import java.util.Locale;

/**
 * Search, hide-unnamed and ordering rules for a scan list.
 *
 * <p>Deliberately operates on plain values (name, address, RSSI, last-seen, pinned) rather than the
 * Activity's rows, so the rules can be unit tested without Android and reused by both scanners.
 * Pinned devices always sort first; the chosen order applies inside each group.
 */
public final class ScanFilter {

    /** How the unpinned part of a list is ordered. */
    public enum Sort {
        SIGNAL, NAME, SEEN
    }

    private ScanFilter() {
    }

    /** True when the row survives the query and the hide-unnamed switch. */
    public static boolean matches(String name, String address, String query, boolean hideUnnamed) {
        String shownName = name == null ? "" : name.trim();
        if (hideUnnamed && looksUnnamed(shownName)) {
            return false;
        }
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return true;
        }
        String shownAddress = address == null ? "" : address.toLowerCase(Locale.ROOT);
        return shownName.toLowerCase(Locale.ROOT).contains(q) || shownAddress.contains(q);
    }

    /** The app's own placeholders for a device that advertised no name. */
    public static boolean looksUnnamed(String name) {
        if (name == null) {
            return true;
        }
        String trimmed = name.trim();
        return trimmed.isEmpty()
                || trimmed.startsWith("(name not advertised)")
                || trimmed.startsWith("(unnamed");
    }

    /**
     * Orders two rows: pinned first, then the chosen sort. A device with no reported signal
     * (RSSI 0) sorts after every measured one under SIGNAL, and names compare case-insensitively.
     */
    public static int compare(boolean pinnedA, int rssiA, long seenA, String nameA,
                              boolean pinnedB, int rssiB, long seenB, String nameB, Sort sort) {
        if (pinnedA != pinnedB) {
            return pinnedA ? -1 : 1;
        }
        if (sort == Sort.NAME) {
            int byName = safe(nameA).compareToIgnoreCase(safe(nameB));
            return byName != 0 ? byName : safe(nameA).compareTo(safe(nameB));
        }
        if (sort == Sort.SEEN) {
            return seenA == seenB ? 0 : (seenA > seenB ? -1 : 1);
        }
        boolean knownA = rssiA != 0;
        boolean knownB = rssiB != 0;
        if (knownA != knownB) {
            return knownA ? -1 : 1;
        }
        if (rssiA != rssiB) {
            return rssiA > rssiB ? -1 : 1;
        }
        int byName = safe(nameA).compareToIgnoreCase(safe(nameB));
        return byName != 0 ? byName : (seenA == seenB ? 0 : (seenA > seenB ? -1 : 1));
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
