package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class ActivityLogTest {

    @Test
    public void linesKeepArrivalOrder() {
        ActivityLog log = new ActivityLog();
        log.add("12:00:00  scan started");
        log.add("12:00:01  connection opened");

        List<String> entries = log.entries();

        assertEquals(2, entries.size());
        assertEquals("12:00:00  scan started", entries.get(0));
        assertEquals("12:00:01  connection opened", entries.get(1));
    }

    @Test
    public void aStreamCannotGrowTheLogPastTheCap() {
        ActivityLog log = new ActivityLog();
        for (int i = 0; i < ActivityLog.MAX_ENTRIES * 10; i++) {
            log.add("value " + i);
        }

        assertEquals(ActivityLog.MAX_ENTRIES, log.size());
        assertEquals("value " + (ActivityLog.MAX_ENTRIES * 10 - 1), log.entries().get(log.size() - 1));
    }

    @Test
    public void oldestLinesAreDroppedFirst() {
        ActivityLog log = new ActivityLog();
        for (int i = 0; i < ActivityLog.MAX_ENTRIES + 3; i++) {
            log.add("line " + i);
        }

        assertEquals("line 3", log.entries().get(0));
        assertEquals("line " + (ActivityLog.MAX_ENTRIES + 2), log.entries().get(log.size() - 1));
    }

    @Test
    public void nullLinesAreIgnored() {
        ActivityLog log = new ActivityLog();
        log.add(null);

        assertEquals(0, log.size());
    }

    @Test
    public void clearEmptiesTheLog() {
        ActivityLog log = new ActivityLog();
        log.add("line");

        log.clear();

        assertTrue(log.entries().isEmpty());
        assertEquals(0, log.size());
    }
}
