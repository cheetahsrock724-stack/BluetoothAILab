package com.bluetoothailab;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class DiagnosticsTest {

    @Test public void reportKeepsFactOrderAndHeader() {
        List<Diagnostics.Fact> facts = Arrays.asList(
                new Diagnostics.Fact("Adapter", "enabled"),
                new Diagnostics.Fact("SDK", "33"));
        String report = Diagnostics.report("1.0.0", "2026-12-06T10:00:00Z", facts);
        assertTrue(report.startsWith(Diagnostics.TITLE + "\nGenerated: 2026-12-06T10:00:00Z\nApp: 1.0.0"));
        assertTrue(report.indexOf("Adapter: enabled") < report.indexOf("SDK: 33"));
        assertTrue(report.endsWith("End of report.\n"));
    }

    @Test public void multilineValuesAreIndentedUnderTheirLabel() {
        String report = Diagnostics.report("1", "now", Arrays.asList(
                new Diagnostics.Fact("Permissions", "BLUETOOTH_SCAN: granted\nBLUETOOTH_CONNECT: denied")));
        assertTrue(report.contains("Permissions: BLUETOOTH_SCAN: granted\n  BLUETOOTH_CONNECT: denied"));
    }

    @Test public void missingAndEmptyValuesReadAsPlaceholders() {
        String report = Diagnostics.report(null, null, Arrays.asList(
                Diagnostics.fact("Adapter", null),
                new Diagnostics.Fact("Audio", "   "),
                new Diagnostics.Fact("  ", "ignored"),
                null));
        assertTrue(report.contains("App: unknown"));
        assertTrue(report.contains("Generated: unknown"));
        assertTrue(report.contains("Adapter: not available"));
        assertTrue(report.contains("Audio: (none)"));
        assertFalse("a blank label is not printed", report.contains("ignored"));
    }

    @Test public void anEmptyFactListStillGivesACompleteReport() {
        String report = Diagnostics.report("1", "now", new ArrayList<>());
        assertTrue(report.contains(Diagnostics.TITLE));
        assertTrue(report.contains("End of report."));
    }
}
