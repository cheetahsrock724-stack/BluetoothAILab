package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HackReportTest {

    @Test
    public void anEmptyRunSaysNothingWasRead() {
        HackReport report = new HackReport();

        assertTrue(report.isEmpty());
        assertEquals(0, report.size());
        assertEquals("HACK RESULTS · nothing was read.", report.summary());
    }

    @Test
    public void valuesAreSummarisedInReadOrderWithTheirLengths() {
        HackReport report = new HackReport();
        report.add("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", new byte[] {0x4c, 0x45, 0x44});
        report.add("00002a00-0000-1000-8000-00805f9b34fb", new byte[] {1});

        assertEquals(2, report.size());
        assertEquals(0, report.failures());
        assertFalse(report.isEmpty());
        assertEquals("HACK RESULTS · 2 value(s)\n"
                + "6b1d0002 · 4C 45 44 (3 B)\n"
                + "Device Name · 01 (1 B)", report.summary());
    }

    @Test
    public void aFailedReadIsCountedAndNamedInsteadOfBeingDropped() {
        HackReport report = new HackReport();
        report.add("6b1d0002-9a4f", new byte[] {1});
        report.add("00002a00-0000", null);

        assertEquals(2, report.size());
        assertEquals(1, report.failures());
        assertEquals("HACK RESULTS · 1 value(s) · 1 failed\n"
                + "6b1d0002 · 01 (1 B)\n"
                + "00002a00 · read failed", report.summary());
    }

    @Test
    public void aStandardUuidIsNamedAndAVendorOneKeepsItsHex() {
        HackReport report = new HackReport();
        report.add("00002a19-0000-1000-8000-00805f9b34fb", new byte[] {87});

        assertEquals("HACK RESULTS · 1 value(s)\nBattery Level · 87 % (1 B)", report.summary());
    }

    @Test
    public void anEmptyValueIsAValueNotAFailure() {
        HackReport report = new HackReport();
        report.add("abcdef01-2345", new byte[0]);

        assertEquals(0, report.failures());
        assertTrue(report.summary().contains("abcdef01 ·  (0 B)"));
    }

    @Test
    public void rowsKeepTheirOrderAndAreCopiedOut() {
        HackReport report = new HackReport();
        report.add("aaaaaaaa-1", new byte[] {1});
        report.add("bbbbbbbb-2", new byte[] {2});

        assertEquals("aaaaaaaa-1", report.rows().get(0).characteristicUuid);
        assertEquals("bbbbbbbb-2", report.rows().get(1).characteristicUuid);
        report.rows().clear();
        assertEquals("the caller cannot empty the report", 2, report.size());
    }

    @Test
    public void clearingDropsEverythingForTheNextRun() {
        HackReport report = new HackReport();
        report.add("aaaaaaaa-1", new byte[] {1});

        report.clear();

        assertTrue(report.isEmpty());
        assertEquals("HACK RESULTS · nothing was read.", report.summary());
    }

    @Test
    public void uuidsAreShortenedForTheSummary() {
        assertEquals("6b1d0002", HackReport.shorten("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01"));
        assertEquals("short", HackReport.shorten("short"));
        assertEquals("?", HackReport.shorten(null));
    }
}
