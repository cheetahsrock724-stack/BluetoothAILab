package com.bluetoothailab;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class NotificationStatsTest {

    private static final String CHAR_A = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";
    private static final String CHAR_B = "00002a00-0000-1000-8000-00805f9b34fb";

    private static List<NotificationLog.Entry> entries(long... stamps) {
        NotificationLog log = new NotificationLog();
        for (long at : stamps) {
            log.add(at, CHAR_A, new byte[] {1}, false);
        }
        return log.entries();
    }

    @Test
    public void noValuesMeansNoIntervals() {
        NotificationStats stats = NotificationStats.of(entries());

        assertEquals(0, stats.count());
        assertEquals(0, stats.spanMillis());
        assertEquals(0, stats.valuesPerSecond(), 0.0001);
        assertEquals(0, stats.byCharacteristic().size());
        assertTrue(stats.isEmpty());
        assertEquals("No notification values yet.", stats.describe());
        assertTrue(NotificationStats.of(null).isEmpty());
    }

    @Test
    public void aSingleValueHasNoInterval() {
        NotificationStats stats = NotificationStats.of(entries(5000));

        assertEquals(1, stats.count());
        assertEquals(0, stats.spanMillis());
        assertEquals(0, stats.valuesPerSecond(), 0.0001);
        assertEquals("1 value · a single value has no interval to measure.", stats.describe());
    }

    @Test
    public void twoValuesGiveOneInterval() {
        NotificationStats stats = NotificationStats.of(entries(1000, 3000));

        assertEquals(2, stats.count());
        assertEquals(2000, stats.spanMillis());
        assertEquals(2000, stats.minIntervalMillis());
        assertEquals(2000, stats.maxIntervalMillis());
        assertEquals(2000, stats.medianIntervalMillis(), 0.0001);
        assertEquals(1.00, stats.valuesPerSecond(), 0.0001);
        assertEquals("2 values in 2.00 s · 1.00/s · intervals min 2.00 s · median 2.00 s · max 2.00 s",
                stats.describe());
    }

    @Test
    public void theMedianOfAnOddNumberOfIntervalsIsTheMiddleOne() {
        // gaps: 100, 300, 200 → sorted 100, 200, 300
        NotificationStats stats = NotificationStats.of(entries(0, 100, 400, 600));

        assertEquals(4, stats.count());
        assertEquals(100, stats.minIntervalMillis());
        assertEquals(300, stats.maxIntervalMillis());
        assertEquals(200, stats.medianIntervalMillis(), 0.0001);
        assertEquals(600, stats.spanMillis());
        assertEquals(6.67, stats.valuesPerSecond(), 0.01);
    }

    @Test
    public void theMedianOfAnEvenNumberOfIntervalsAveragesTheTwoMiddleOnes() {
        NotificationStats stats = NotificationStats.of(entries(0, 1000, 3001));

        assertEquals(1500.5, stats.medianIntervalMillis(), 0.0001);
        assertEquals(1000, stats.minIntervalMillis());
        assertEquals(2001, stats.maxIntervalMillis());
    }

    @Test
    public void outOfOrderEntriesStillGiveNonNegativeIntervals() {
        NotificationStats stats = NotificationStats.of(entries(3000, 1000, 2000));

        assertEquals(3, stats.count());
        assertEquals(2000, stats.spanMillis());
        assertEquals(1000, stats.minIntervalMillis());
        assertEquals(1000, stats.maxIntervalMillis());
        assertEquals(1.50, stats.valuesPerSecond(), 0.0001);
    }

    @Test
    public void identicalTimestampsDoNotDivideByZero() {
        NotificationStats stats = NotificationStats.of(entries(500, 500, 500));

        assertEquals(3, stats.count());
        assertEquals(0, stats.spanMillis());
        assertEquals(0, stats.valuesPerSecond(), 0.0001);
        assertEquals(0, stats.minIntervalMillis());
        assertEquals(0, stats.maxIntervalMillis());
        assertEquals("3 values in 0 ms · 0.00/s · intervals min 0 ms · median 0 ms · max 0 ms",
                stats.describe());
    }

    @Test
    public void valuesAreCountedPerCharacteristicInFirstArrivalOrder() {
        NotificationLog log = new NotificationLog();
        log.add(3, CHAR_A, new byte[] {1}, false);
        log.add(1, CHAR_B, new byte[] {1}, true);
        log.add(2, CHAR_A, new byte[] {1}, false);

        NotificationStats stats = NotificationStats.of(log.entries());

        assertEquals(2, stats.byCharacteristic().size());
        assertArrayEquals(new String[] {CHAR_B, CHAR_A},
                stats.byCharacteristic().keySet().toArray(new String[0]));
        assertEquals(Integer.valueOf(1), stats.byCharacteristic().get(CHAR_B));
        assertEquals(Integer.valueOf(2), stats.byCharacteristic().get(CHAR_A));
    }

    @Test
    public void durationsSwitchUnits() {
        assertEquals("999 ms", NotificationStats.formatDuration(999));
        assertEquals("1.00 s", NotificationStats.formatDuration(1000));
        assertEquals("5.00 s", NotificationStats.formatDuration(5000));
        assertEquals("1.0 min", NotificationStats.formatDuration(60000));
        assertEquals("2.1 min", NotificationStats.formatDuration(125000));
    }
}
