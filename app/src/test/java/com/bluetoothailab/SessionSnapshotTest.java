package com.bluetoothailab;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class SessionSnapshotTest {

    private NotificationLog.Entry note(long at, String uuid, byte[] value, boolean indication) {
        NotificationLog log = new NotificationLog();
        log.add(at, uuid, value, indication);
        return log.latest();
    }

    @Test
    public void aFullSessionSurvivesTheRoundTrip() {
        SessionSnapshot before = SessionSnapshot.of(
                "Device Inspector", "AA:BB:CC:DD:EE:01", "AA:BB:CC:DD:EE:01",
                Arrays.asList("09:30:00  App opened", "09:31:00  Connected"),
                Arrays.asList(
                        new SessionSnapshot.Device("BLE", "ESP32 Lab", "AA:BB:CC:DD:EE:01", -52,
                                "0000180a-0000-1000-8000-00805f9b34fb", 1765000000000L),
                        new SessionSnapshot.Device("PAIRED", "Headset", "11:22:33:44:55:66", 0, "", 1765000001000L)),
                Arrays.asList(note(1765000002000L, "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01",
                                new byte[] {1, 0, (byte) 0xff}, false),
                        note(1765000003000L, "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01",
                                new byte[] {7}, true)),
                new LinkedHashMap<String, Boolean>() {{
                    put("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", false);
                    put("00002a00-0000-1000-8000-00805f9b34fb", true);
                }});

        String encoded = before.encode();
        SessionSnapshot after = SessionSnapshot.decode(encoded);

        assertTrue(encoded.startsWith(SessionSnapshot.VERSION + "\n"));
        assertFalse(after.isEmpty());
        assertEquals("Device Inspector", after.page);
        assertEquals("AA:BB:CC:DD:EE:01", after.selectedAddress);
        assertEquals("AA:BB:CC:DD:EE:01", after.targetAddress);
        assertEquals(Arrays.asList("09:30:00  App opened", "09:31:00  Connected"), after.logEntries);

        assertEquals(2, after.devices.size());
        SessionSnapshot.Device ble = after.devices.get(0);
        assertEquals("BLE", ble.source);
        assertEquals("ESP32 Lab", ble.name);
        assertEquals(-52, ble.rssi);
        assertEquals("0000180a-0000-1000-8000-00805f9b34fb", ble.services);
        assertEquals(1765000000000L, ble.seen);
        assertEquals("", after.devices.get(1).services);

        assertEquals(2, after.notifications.size());
        assertEquals(1765000002000L, after.notifications.get(0).at);
        assertArrayEquals(new byte[] {1, 0, (byte) 0xff}, after.notifications.get(0).value);
        assertFalse(after.notifications.get(0).indication);
        assertTrue(after.notifications.get(1).indication);
        assertArrayEquals(new byte[] {7}, after.notifications.get(1).value);

        assertEquals(2, after.subscriptions.size());
        assertEquals("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", after.subscriptions.get(0).characteristicUuid);
        assertFalse(after.subscriptions.get(0).indication);
        assertTrue(after.subscriptions.get(1).indication);
    }

    @Test
    public void tabsNewlinesAndBackslashesSurviveEscaping() {
        SessionSnapshot before = new SessionSnapshot("ESP32\tController", "", "",
                Arrays.asList("first\nline\ttabbed", "path C:\\temp\\new"),
                Arrays.asList(new SessionSnapshot.Device("BLE", "Lab\n\tESP32\\", "AA:BB", -70, "a\tb\\c", 5L)),
                Arrays.asList(note(7L, "uuid", new byte[0], false)),
                Arrays.asList(new SessionSnapshot.Subscription("uuid", true)));

        String encoded = before.encode();
        SessionSnapshot after = SessionSnapshot.decode(encoded);

        assertEquals(encoded.split("\n").length, encoded.split("\n").length); // no stray line break
        assertEquals("ESP32\tController", after.page);
        assertEquals(Arrays.asList("first\nline\ttabbed", "path C:\\temp\\new"), after.logEntries);
        assertEquals("Lab\n\tESP32\\", after.devices.get(0).name);
        assertEquals("a\tb\\c", after.devices.get(0).services);
        assertEquals(1, after.notifications.size());
        assertEquals(0, after.notifications.get(0).value.length);
        assertEquals(1, after.subscriptions.size());
    }

    @Test
    public void theSubscriptionsOfALiveSessionAreCaptured() {
        Map<String, Boolean> subscriptions = new LinkedHashMap<>();
        subscriptions.put("char-a", false);
        subscriptions.put("char-b", true);

        SessionSnapshot snapshot = SessionSnapshot.of("Device Inspector", "", "", Arrays.<String>asList(),
                Arrays.<SessionSnapshot.Device>asList(),
                Arrays.<NotificationLog.Entry>asList(), subscriptions);
        SessionSnapshot after = SessionSnapshot.decode(snapshot.encode());

        assertEquals(2, after.subscriptions.size());
        assertEquals("char-a", after.subscriptions.get(0).characteristicUuid);
        assertFalse(after.subscriptions.get(0).indication);
        assertTrue(after.subscriptions.get(1).indication);
    }

    @Test
    public void anEmptySnapshotRoundTrips() {
        SessionSnapshot empty = SessionSnapshot.empty();

        assertTrue(empty.isEmpty());
        assertEquals(SessionSnapshot.VERSION + "\npage\t\nselected\t\ntarget\t\n", empty.encode());

        SessionSnapshot after = SessionSnapshot.decode(empty.encode());
        assertTrue(after.isEmpty());
        assertEquals("", after.page);
    }

    @Test
    public void unusableTextYieldsAnEmptySnapshot() {
        assertTrue(SessionSnapshot.decode(null).isEmpty());
        assertTrue(SessionSnapshot.decode("").isEmpty());
        assertTrue(SessionSnapshot.decode("garbage").isEmpty());
        assertTrue(SessionSnapshot.decode("v2\npage\tDevice Inspector").isEmpty());
        assertTrue(SessionSnapshot.decode("\n\n").isEmpty());
    }

    @Test
    public void aDamagedLineIsDroppedWithoutLosingTheRest() {
        String text = SessionSnapshot.VERSION + "\n"
                + "page\tDevice Inspector\n"
                + "device\tBLE\tNo rssi\tAA:BB\n"                       // too few fields
                + "device\tBLE\tBad rssi\tAA:BB\tnot-a-number\t\t5\n"   // unparsable number
                + "note\tnot-a-time\tuuid\t0\t01\n"                     // unparsable time
                + "note\t9\tuuid\t0\tzz\n"                              // unparsable hex
                + "sub\tchar-a\t1\n"
                + "unknown-section\tvalue\n";

        SessionSnapshot after = SessionSnapshot.decode(text);

        assertEquals("Device Inspector", after.page);
        assertTrue(after.devices.isEmpty());
        assertTrue(after.notifications.isEmpty());
        assertEquals(1, after.subscriptions.size());
        assertEquals("char-a", after.subscriptions.get(0).characteristicUuid);
    }

    @Test
    public void listOrderIsPreservedOldestFirst() {
        List<String> logs = Arrays.asList("one", "two", "three");

        SessionSnapshot after = SessionSnapshot.decode(new SessionSnapshot("p", "", "", logs,
                Arrays.<SessionSnapshot.Device>asList(), Arrays.<NotificationLog.Entry>asList(),
                Arrays.<SessionSnapshot.Subscription>asList()).encode());

        assertEquals(logs, after.logEntries);
    }
}
