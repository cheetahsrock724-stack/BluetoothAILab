package com.bluetoothailab;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class SessionExportTest {

    private static final String LAST_SEEN = "2026-12-06T04:20:00";
    private static final String CHAR_UUID = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";

    private static SessionExport.Device device(String source, String name, String address, int rssi, String services) {
        return new SessionExport.Device(source, name, address, rssi, services, LAST_SEEN);
    }

    private static SessionExport.Notification notification(String type, String time, String uuid, String hex) {
        return new SessionExport.Notification(type, "ESP32", "AA:BB:CC:DD:EE:FF", time, uuid, hex);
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
    public void headerListsTheElevenColumns() {
        assertEquals("record_type,source,name,address,rssi_dbm,advertised_services,last_seen,time,message,"
                + "characteristic_uuid,value_hex", SessionExport.CSV_HEADER);
        assertEquals(11, fields(SessionExport.CSV_HEADER).size());
    }

    @Test
    public void emptySessionIsOnlyTheHeader() {
        String csv = SessionExport.csv(Collections.<SessionExport.Device>emptyList(),
                Collections.<SessionExport.Notification>emptyList(), Collections.<String>emptyList());

        assertEquals(SessionExport.CSV_HEADER + "\n", csv);
        assertEquals(1, lines(csv).size());
    }

    @Test
    public void deviceNotificationAndLogRowsShareTheSameElevenColumns() {
        String csv = SessionExport.csv(
                Arrays.asList(device("BLE", "ESP32 \"lab\", v2", "AA:BB:CC:DD:EE:FF", -55,
                        "0000180d-0000-1000-8000-00805f9b34fb, 0000180f-0000-1000-8000-00805f9b34fb")),
                Arrays.asList(notification("notify", "04:20:02", CHAR_UUID, "01 02")),
                Arrays.asList("04:20:01  App opened", "04:20:05  BLE observed: X, Y"));

        List<String> rows = lines(csv);
        assertEquals(5, rows.size());
        for (String row : rows) {
            assertEquals("expected 11 columns in: " + row, 11, fields(row).size());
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
        assertEquals("", deviceRow.get(9));
        assertEquals("", deviceRow.get(10));
        assertTrue(rows.get(1).contains("\"ESP32 \"\"lab\"\", v2\""));

        List<String> logRow = fields(rows.get(3));
        assertEquals("log", logRow.get(0));
        for (int i = 1; i <= 6; i++) {
            assertEquals("device column " + i + " must be empty", "", logRow.get(i));
        }
        assertEquals("04:20:01", logRow.get(7));
        assertEquals("App opened", logRow.get(8));
        assertEquals("", logRow.get(9));
        assertEquals("", logRow.get(10));
        assertEquals("BLE observed: X, Y", fields(rows.get(4)).get(8));
    }

    @Test
    public void notificationRowCarriesKindDeviceTimeAndValue() {
        String csv = SessionExport.csv(Collections.<SessionExport.Device>emptyList(),
                Arrays.asList(notification("indicate", "04:20:02", CHAR_UUID, "4F 4E")),
                Collections.<String>emptyList());

        List<String> row = fields(lines(csv).get(1));
        assertEquals("notification", row.get(0));
        assertEquals("indicate", row.get(1));
        assertEquals("ESP32", row.get(2));
        assertEquals("AA:BB:CC:DD:EE:FF", row.get(3));
        assertEquals("", row.get(4));
        assertEquals("", row.get(5));
        assertEquals("", row.get(6));
        assertEquals("04:20:02", row.get(7));
        assertEquals("", row.get(8));
        assertEquals(CHAR_UUID, row.get(9));
        assertEquals("4F 4E", row.get(10));
    }

    @Test
    public void pairedDeviceLeavesRssiAndServicesEmpty() {
        String csv = SessionExport.csv(
                Arrays.asList(device("PAIRED", "plain", "11:22:33:44:55:66", 0, "")),
                Collections.<SessionExport.Notification>emptyList(),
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
    public void csvCellNeutralisesFormulaStarters() {
        assertEquals("'=1+1", SessionExport.csvCell("=1+1"));
        assertEquals("'+SUM(A1:A9)", SessionExport.csvCell("+SUM(A1:A9)"));
        assertEquals("'-1+1", SessionExport.csvCell("-1+1"));
        assertEquals("'@SUM(A1)", SessionExport.csvCell("@SUM(A1)"));
        assertEquals("'\tleading tab", SessionExport.csvCell("\tleading tab"));
    }

    @Test
    public void aNeutralisedCellIsStillQuotedWhenItNeedsToBe() {
        assertEquals("\"'=A1,B1\"", SessionExport.csvCell("=A1,B1"));
        assertEquals("\"'=HYPERLINK(\"\"http://x\"\",\"\"y\"\")\"",
                SessionExport.csvCell("=HYPERLINK(\"http://x\",\"y\")"));
    }

    @Test
    public void ordinaryCellsAreLeftExactlyAsTheyAre() {
        assertEquals("ESP32", SessionExport.csvCell("ESP32"));
        assertEquals("4F 4E", SessionExport.csvCell("4F 4E"));
        assertEquals("A4:CF:12:34:56:78", SessionExport.csvCell("A4:CF:12:34:56:78"));
        assertEquals("a=b", SessionExport.csvCell("a=b"));
        assertEquals("", SessionExport.csvCell(""));
    }

    @Test
    public void aHostileDeviceNameCannotBecomeAFormulaInTheRow() {
        String csv = SessionExport.csv(
                Arrays.asList(device("BLE", "=cmd|'/C calc'!A0", "AA:BB:CC:DD:EE:FF", -52, "")),
                Collections.<SessionExport.Notification>emptyList(),
                Collections.<String>emptyList());

        List<String> row = fields(lines(csv).get(1));
        assertEquals("'=cmd|'/C calc'!A0", row.get(2));
        assertEquals("-52", row.get(4));
        assertFalse("the RSSI column must stay numeric: " + csv, csv.contains("'-52"));
    }

    @Test
    public void splitLogSeparatesTimeFromMessage() {
        assertArrayEquals(new String[]{"04:20:01", "App opened"}, SessionExport.splitLog("04:20:01  App opened"));
        assertArrayEquals(new String[]{"", "no timestamp"}, SessionExport.splitLog("no timestamp"));
    }
}
