package com.bluetoothailab;

import static org.junit.Assert.assertEquals;

import java.util.TimeZone;

import org.junit.After;
import org.junit.Test;

/**
 * Exported ISO timestamps must say which zone they are in, so a file recorded on one phone can still
 * be placed in time on another. The clock is fixed and the zone is changed per test.
 */
public class ExportTimestampTest {

    /** 2026-12-06T09:30:00Z. */
    private static final long WINTER = 1796549400000L;
    /** 2026-07-01T09:30:00Z, the same clock time in the other half of the year. */
    private static final long SUMMER = 1782898200000L;

    private final TimeZone original = TimeZone.getDefault();

    @After
    public void restoreZone() {
        TimeZone.setDefault(original);
    }

    private static void useZone(String id) {
        TimeZone.setDefault(TimeZone.getTimeZone(id));
    }

    @Test
    public void utcPrintsAZuluSuffixWithNoLocalShift() {
        useZone("UTC");

        assertEquals("2026-12-06T09:30:00Z", SessionExport.iso(WINTER));
    }

    @Test
    public void theOffsetFollowsDaylightSavingForTheSameZone() {
        useZone("Europe/Berlin");

        assertEquals("2026-12-06T10:30:00+01:00", SessionExport.iso(WINTER));
        assertEquals("2026-07-01T11:30:00+02:00", SessionExport.iso(SUMMER));
    }

    @Test
    public void westernZonesCarryAMinusOffset() {
        useZone("America/New_York");

        assertEquals("2026-12-06T04:30:00-05:00", SessionExport.iso(WINTER));
    }

    @Test
    public void halfHourOffsetsKeepTheirMinutes() {
        useZone("Asia/Kolkata");

        assertEquals("2026-12-06T15:00:00+05:30", SessionExport.iso(WINTER));
    }

    @Test
    public void negativeHalfHourOffsetsKeepBothTheSignAndTheMinutes() {
        useZone("America/St_Johns");

        assertEquals("2026-12-06T06:00:00-03:30", SessionExport.iso(WINTER));
    }

    @Test
    public void theLocalClockIsTheUtcClockPlusTheOffset() {
        useZone("Pacific/Auckland");

        // 09:30Z in December is 22:30 the same day in New Zealand's daylight time.
        assertEquals("2026-12-06T22:30:00+13:00", SessionExport.iso(WINTER));
    }
}
