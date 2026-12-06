package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class NotificationLogTest {

    private static final String CHAR_A = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";

    @Test
    public void entriesKeepArrivalOrderWithTheirKind() {
        NotificationLog log = new NotificationLog();
        log.add(1_000L, CHAR_A, new byte[] {1, 2}, false);
        log.add(2_000L, CHAR_A, new byte[] {3}, true);

        List<NotificationLog.Entry> entries = log.entries();

        assertEquals(2, entries.size());
        assertEquals(1_000L, entries.get(0).at);
        assertEquals("notify", entries.get(0).type());
        assertEquals("indicate", entries.get(1).type());
        assertEquals(CHAR_A, entries.get(1).characteristicUuid);
    }

    @Test
    public void valuesAreCopiedOnTheWayIn() {
        NotificationLog log = new NotificationLog();
        byte[] value = {1, 2, 3};
        log.add(1_000L, CHAR_A, value, false);

        value[0] = 9;

        assertEquals("01 02 03", NotificationLog.hex(log.entries().get(0).value));
    }

    @Test
    public void oldestEntriesAreDroppedAtTheCap() {
        NotificationLog log = new NotificationLog();
        for (int i = 0; i < NotificationLog.MAX_ENTRIES + 5; i++) {
            log.add(i, CHAR_A, new byte[] {(byte) i}, false);
        }

        assertEquals(NotificationLog.MAX_ENTRIES, log.size());
        assertEquals(5L, log.entries().get(0).at);
        assertEquals((long) (NotificationLog.MAX_ENTRIES + 4), log.entries().get(log.size() - 1).at);
    }

    @Test
    public void latestIsTheNewestValue() {
        NotificationLog log = new NotificationLog();
        assertNull(log.latest());

        log.add(1_000L, CHAR_A, new byte[] {1}, false);
        log.add(2_000L, CHAR_A, new byte[] {2}, true);

        assertEquals(2_000L, log.latest().at);
        assertEquals("02", NotificationLog.hex(log.latest().value));
    }

    @Test
    public void latestSurvivesTheCapDroppingOldEntries() {
        NotificationLog log = new NotificationLog();
        for (int i = 0; i < NotificationLog.MAX_ENTRIES + 2; i++) {
            log.add(i, CHAR_A, new byte[] {(byte) i}, false);
        }

        assertEquals((long) (NotificationLog.MAX_ENTRIES + 1), log.latest().at);
    }

    @Test
    public void clearingForgetsTheLatestValue() {
        NotificationLog log = new NotificationLog();
        log.add(1_000L, CHAR_A, new byte[] {1}, false);

        log.clear();

        assertNull(log.latest());
    }

    @Test
    public void nullValuesAreIgnored() {
        NotificationLog log = new NotificationLog();
        log.add(1_000L, CHAR_A, null, false);

        assertEquals(0, log.size());
    }

    @Test
    public void hexUsesUppercaseBytesSeparatedBySpaces() {
        assertEquals("(no value)", NotificationLog.hex(null));
        assertEquals("", NotificationLog.hex(new byte[0]));
        assertEquals("4F 4E", NotificationLog.hex(new byte[] {0x4F, 0x4E}));
        assertEquals("00 FF", NotificationLog.hex(new byte[] {0, (byte) 0xFF}));
    }

    @Test
    public void textIsOnlyReturnedForPrintableValues() {
        assertEquals("LED ON", NotificationLog.text("LED ON".getBytes()));
        assertNull(NotificationLog.text(null));
        assertNull(NotificationLog.text(new byte[0]));
        assertNull(NotificationLog.text(new byte[] {0x01, 0x41}));
        assertNull(NotificationLog.text(new byte[] {(byte) 0x80}));
    }

    @Test
    public void clearEmptiesTheHistory() {
        NotificationLog log = new NotificationLog();
        log.add(1_000L, CHAR_A, new byte[] {1}, false);
        log.add(2_000L, CHAR_A, new byte[] {2}, true);

        log.clear();

        assertTrue(log.entries().isEmpty());
        assertEquals(0, log.size());
    }
}
