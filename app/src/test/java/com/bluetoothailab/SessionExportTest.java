package com.bluetoothailab;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class SessionExportTest {

    private static final String LAST_SEEN = "2026-12-06T04:20:00";

    private static SessionExport.Device device(String source, String name, String address, int rssi, String services) {
        return new SessionExport.Device(source, name, address, rssi, services, LAST_SEEN);
    }

    private static List<String> lines(String csv) {
        String trimmed = csv.endsWith("\n") ? csv.substring(0, csv.length() - 1) : csv;
        return Arrays.asList(trimmed.split("\n", -1));
    }

    /** Minimal RFC-4180 style reader: quoted fields, doubled inner quotes, commas inside quotes. */
    private static List<String> fields(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString());
        return fields;
    }

    @Test
    public void headerListsTheNineColumns() {
        assertEquals("record_type,source,name,address,rssi_dbm,advertised_services,last_seen,time,message",
                SessionExport.CSV_HEADER);
        assertEquals(9, fields(SessionExport.CSV_HEADER).size());
    }

    @Test
    public void emptySessionIsOnlyTheHeader() {
        String csv = SessionExport.csv(Collections.<SessionExport.Device>emptyList(), Collections.<String>emptyList());

        assertEquals(SessionExport.CSV_HEADER + "\n", csv);
        assertEquals(1, lines(csv).size());
    }

    @Test
    public void deviceAndLogRowsShareTheSameNineColumns() {
        String csv = SessionExport.csv(
                Arrays.asList(device("BLE", "ESP32 \"lab\", v2", "AA:BB:CC:DD:EE:FF", -55,
                        "0000180d-0000-1000-8000-00805f9b34fb, 0000180f-0000-1000-8000-00805f9b34fb")),
                Arrays.asList("04:20:01  App opened", "04:20:05  BLE observed: X, Y"));

        List<String> rows = lines(csv);
        assertEquals(4, rows.size());
        for (String row : rows) {
            assertEquals("expected 9 columns in: " + row, 9, fields(row).size());
        }

        List<String> deviceRow = fields(rows.get(1));
        assertEquals("device", deviceRow.get(0));
        assertEquals("BLE", deviceRow.get(1));
        assertEquals("ESP32 \"lab\", v2", deviceRow.get(2));
        assertEquals("AA:BB:CC:DD:EE:FF", deviceRow.get(3));
        assertEquals("-55", deviceRow.get(4));
        assertEquals(LAST_SEEN, deviceRow.get(6));
        assertEquals("", deviceRow.get(7));
        assertEquals("", deviceRow.get(8));
        assertTrue(rows.get(1).contains("\"ESP32 \"\"lab\"\", v2\""));

        List<String> logRow = fields(rows.get(2));
        assertEquals("log", logRow.get(0));
        for (int i = 1; i <= 6; i++) {
            assertEquals("device column " + i + " must be empty", "", logRow.get(i));
        }
        assertEquals("04:20:01", logRow.get(7));
        assertEquals("App opened", logRow.get(8));
        assertEquals("BLE observed: X, Y", fields(rows.get(3)).get(8));
    }

    @Test
    public void pairedDeviceLeavesRssiAndServicesEmpty() {
        String csv = SessionExport.csv(
                Arrays.asList(device("PAIRED", "plain", "11:22:33:44:55:66", 0, "")),
                Collections.<String>emptyList());

        List<String> row = fields(lines(csv).get(1));
        assertEquals("", row.get(4));
        assertEquals("", row.get(5));
    }

    @Test
    public void csvCellQuotesCommasQuotesAndLineBreaks() {
        assertEquals("", SessionExport.csvCell(null));
        assertEquals("", SessionExport.csvCell(""));
        assertEquals("plain", SessionExport.csvCell("plain"));
        assertEquals("\"a,b\"", SessionExport.csvCell("a,b"));
        assertEquals("\"say \"\"hi\"\"\"", SessionExport.csvCell("say \"hi\""));
        assertEquals("\"line1\nline2\"", SessionExport.csvCell("line1\nline2"));
        assertEquals("\"carriage\rreturn\"", SessionExport.csvCell("carriage\rreturn"));
    }

    @Test
    public void splitLogSeparatesTimeFromMessage() {
        assertArrayEquals(new String[]{"04:20:01", "App opened"}, SessionExport.splitLog("04:20:01  App opened"));
        assertArrayEquals(new String[]{"", "no timestamp"}, SessionExport.splitLog("no timestamp"));
    }
}
