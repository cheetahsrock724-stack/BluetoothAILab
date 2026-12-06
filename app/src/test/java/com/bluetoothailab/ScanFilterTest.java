package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScanFilterTest {

    @Test public void queryMatchesNameOrAddressAndIgnoresCase() {
        assertTrue(ScanFilter.matches("BtAILab Buds", "A4:CF:12:34:56:78", "buds", false));
        assertTrue(ScanFilter.matches("BtAILab Buds", "A4:CF:12:34:56:78", "a4:cf", false));
        assertFalse(ScanFilter.matches("BtAILab Buds", "A4:CF:12:34:56:78", "esp32", false));
        assertTrue(ScanFilter.matches("Anything", "00:11", "  ", false));
    }

    @Test public void hideUnnamedDropsTheAppsPlaceholders() {
        assertFalse(ScanFilter.matches("(name not advertised)", "00:11", "", true));
        assertTrue(ScanFilter.matches("(name not advertised)", "00:11", "", false));
        assertFalse(ScanFilter.matches("(unnamed device)", "00:11", "", true));
        assertFalse(ScanFilter.matches("   ", "00:11", "", true));
        assertTrue(ScanFilter.matches("Speaker", "00:11", "", true));
    }

    @Test public void pinnedRowsComeFirstRegardlessOfSignal() {
        assertTrue(ScanFilter.compare(true, -90, 1, "Pinned", false, -40, 2, "Strong", ScanFilter.Sort.SIGNAL) < 0);
        assertTrue(ScanFilter.compare(false, -40, 2, "Strong", true, -90, 1, "Pinned", ScanFilter.Sort.SIGNAL) > 0);
    }

    @Test public void signalSortPutsUnreportedLastThenStrongestFirst() {
        assertTrue(ScanFilter.compare(false, 0, 5, "Unknown", false, -90, 1, "Weak", ScanFilter.Sort.SIGNAL) > 0);
        assertTrue(ScanFilter.compare(false, -50, 1, "Good", false, -80, 5, "Fair", ScanFilter.Sort.SIGNAL) < 0);
    }

    @Test public void nameAndSeenSortsAreAvailable() {
        assertTrue(ScanFilter.compare(false, -90, 5, "Alpha", false, -40, 1, "Beta", ScanFilter.Sort.NAME) < 0);
        assertTrue(ScanFilter.compare(false, -90, 9, "Older", false, -40, 1, "Newer", ScanFilter.Sort.SEEN) < 0);
        assertEquals(0, ScanFilter.compare(false, -70, 3, "Same", false, -70, 3, "Same", ScanFilter.Sort.SEEN));
    }
}
