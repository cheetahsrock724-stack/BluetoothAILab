package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class SessionJsonTest {

    private static final String EXPORTED = "2026-12-06T04:20:00";

    private static SessionJson.Device device(String source, String name, String address, Integer rssi, String... services) {
        return new SessionJson.Device(source, name, address, rssi, Arrays.asList(services), "2026-12-06T04:21:00");
    }

    private static List<SessionJson.Device> noDevices() {
        return Collections.emptyList();
    }

    private static List<String> noLog() {
        return Collections.emptyList();
    }

    private static List<SessionJson.Notification> noNotifications() {
        return Collections.emptyList();
    }

    private static NotificationStats noStats() {
        return NotificationStats.of(Collections.<NotificationLog.Entry>emptyList());
    }

    private static NotificationStats statsOf(long... timestamps) {
        NotificationLog log = new NotificationLog();
        for (long at : timestamps) {
            log.add(at, "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", new byte[] {1}, false);
        }
        return NotificationStats.of(log.entries());
    }

    private static SessionJson.Notification notification(String timeIso, String uuid, String type, String hex, int length) {
        return new SessionJson.Notification(timeIso, uuid, type, hex, length);
    }

    @Test
    public void writesDocumentMetadata() throws Exception {
        String json = SessionJson.build("com.bluetoothailab", "1.0.0", EXPORTED, noDevices(), noNotifications(), noStats(), noLog());

        JSONObject root = new JSONObject(json);
        assertEquals("Bluetooth AI Lab", root.getString("app"));
        assertEquals("com.bluetoothailab", root.getString("package"));
        assertEquals("1.0.0", root.getString("version"));
        assertEquals(EXPORTED, root.getString("exportedAt"));
        assertEquals(0, root.getInt("deviceCount"));
        assertEquals(0, root.getInt("notificationCount"));
        assertEquals(0, root.getJSONArray("devices").length());
        assertEquals(0, root.getJSONArray("notifications").length());
        assertEquals(0, root.getJSONArray("activityLog").length());
        JSONObject stats = root.getJSONObject("notificationStats");
        assertEquals(0, stats.getInt("count"));
        assertEquals(0, stats.getLong("spanMillis"));
        assertEquals(0, stats.getJSONArray("byCharacteristic").length());
        assertTrue(json.endsWith("}\n"));
    }

    @Test
    public void writesDevicesWithSignalUuidArrayAndNullRssi() throws Exception {
        String json = SessionJson.build("pkg", "1", EXPORTED,
                Arrays.asList(
                        device("BLE", "ESP32", "AA:BB:CC:DD:EE:FF", -55, "0000180d-0000-1000-8000-00805f9b34fb",
                                "0000180f-0000-1000-8000-00805f9b34fb"),
                        device("PAIRED", "plain", "11:22:33:44:55:66", null)),
                noNotifications(), noStats(),
                noLog());

        JSONObject root = new JSONObject(json);
        assertEquals(2, root.getInt("deviceCount"));
        JSONArray devices = root.getJSONArray("devices");
        assertEquals(2, devices.length());

        JSONObject ble = devices.getJSONObject(0);
        assertEquals("BLE", ble.getString("source"));
        assertEquals("ESP32", ble.getString("name"));
        assertEquals("AA:BB:CC:DD:EE:FF", ble.getString("address"));
        assertEquals(-55, ble.getInt("rssiDbm"));
        assertEquals(2, ble.getJSONArray("advertisedServices").length());
        assertEquals("0000180f-0000-1000-8000-00805f9b34fb", ble.getJSONArray("advertisedServices").getString(1));
        assertEquals("2026-12-06T04:21:00", ble.getString("lastSeen"));

        JSONObject paired = devices.getJSONObject(1);
        assertTrue(paired.isNull("rssiDbm"));
        assertEquals(0, paired.getJSONArray("advertisedServices").length());
    }

    @Test
    public void writesNotificationsWithKindValueAndLength() throws Exception {
        String json = SessionJson.build("pkg", "1", EXPORTED, noDevices(),
                Arrays.asList(
                        notification("2026-12-06T04:21:30", "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", "notify", "01 02", 2),
                        notification("2026-12-06T04:21:31", "6b1d0003-9a4f-4d1c-8a3e-2f7c5d6e8b01", "indicate", "4F 4E", 2)),
                noStats(), noLog());

        JSONObject root = new JSONObject(json);
        assertEquals(2, root.getInt("notificationCount"));
        JSONArray notifications = root.getJSONArray("notifications");
        assertEquals(2, notifications.length());
        assertEquals("2026-12-06T04:21:30", notifications.getJSONObject(0).getString("time"));
        assertEquals("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01",
                notifications.getJSONObject(0).getString("characteristic"));
        assertEquals("notify", notifications.getJSONObject(0).getString("type"));
        assertEquals("01 02", notifications.getJSONObject(0).getString("valueHex"));
        assertEquals(2, notifications.getJSONObject(0).getInt("length"));
        assertEquals("indicate", notifications.getJSONObject(1).getString("type"));
    }

    @Test
    public void splitsLogEntriesIntoTimeAndMessage() throws Exception {
        String json = SessionJson.build("pkg", "1", EXPORTED, noDevices(), noNotifications(), noStats(),
                Arrays.asList("04:20:01  App opened", "no timestamp"));

        JSONArray log = new JSONObject(json).getJSONArray("activityLog");
        assertEquals(2, log.length());
        assertEquals("04:20:01", log.getJSONObject(0).getString("time"));
        assertEquals("App opened", log.getJSONObject(0).getString("message"));
        assertEquals("", log.getJSONObject(1).getString("time"));
        assertEquals("no timestamp", log.getJSONObject(1).getString("message"));
    }

    @Test
    public void escapesQuotesBackslashesAndControlCharacters() throws Exception {
        String raw = "say \"hi\" \\ back\nnew\tline" + (char) 1 + "end";
        String json = SessionJson.build("pkg", "1", EXPORTED, Arrays.asList(device("BLE", raw, "AA", null)),
                noNotifications(), noStats(), noLog());

        assertEquals(raw, new JSONObject(json).getJSONArray("devices").getJSONObject(0).getString("name"));
        assertTrue(json.contains("\\\"hi\\\""));
        assertTrue(json.contains("\\\\ back"));
        assertTrue(json.contains("\\nnew"));
        assertTrue(json.contains("\\u0001"));
    }

    @Test
    public void nullValuesBecomeEmptyStrings() throws Exception {
        String json = SessionJson.build(null, null, EXPORTED,
                Arrays.asList(new SessionJson.Device(null, null, null, null, new ArrayList<String>(), null)),
                noNotifications(), noStats(), noLog());

        JSONObject root = new JSONObject(json);
        assertEquals("", root.getString("package"));
        JSONObject device = root.getJSONArray("devices").getJSONObject(0);
        assertEquals("", device.getString("source"));
        assertEquals("", device.getString("name"));
        assertEquals("", device.getString("lastSeen"));
        assertTrue(device.isNull("rssiDbm"));
    }

    @Test
    public void writesNotificationRateAndIntervalStats() throws Exception {
        NotificationStats stats = statsOf(1000, 3000, 6000);
        String json = SessionJson.build("pkg", "1", EXPORTED, noDevices(),
                Arrays.asList(notification(EXPORTED, "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", "notify", "01", 1),
                        notification(EXPORTED, "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", "notify", "02", 1),
                        notification(EXPORTED, "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", "notify", "03", 1)),
                stats, noLog());

        JSONObject statsJson = new JSONObject(json).getJSONObject("notificationStats");
        assertEquals(3, statsJson.getInt("count"));
        assertEquals(5000, statsJson.getLong("spanMillis"));
        assertEquals("0.60", statsJson.get("valuesPerSecond").toString());
        assertEquals(2000, statsJson.getLong("minIntervalMillis"));
        assertEquals("2500.00", statsJson.get("medianIntervalMillis").toString());
        assertEquals(3000, statsJson.getLong("maxIntervalMillis"));
        assertEquals(1, statsJson.getJSONArray("byCharacteristic").length());
        assertEquals(3, statsJson.getJSONArray("byCharacteristic").getJSONObject(0).getInt("count"));
        assertTrue(json.contains("\n  \"notificationStats\": {\"count\": 3, \"spanMillis\": 5000,"));
    }

    @Test
    public void outputIsIndentedWithTwoSpacesInDocumentOrder() {
        String json = SessionJson.build("pkg", "1", EXPORTED,
                Arrays.asList(device("BLE", "a", "b", -1)), noNotifications(), noStats(), Arrays.asList("00:00:01  x"));

        assertTrue(json.startsWith("{\n  \"app\": \"Bluetooth AI Lab\",\n  \"package\": \"pkg\","));
        assertTrue(json.contains("\n    {\"source\": \"BLE\""));
        assertTrue(json.contains("  \"activityLog\": [\n    {\"time\": \"00:00:01\", \"message\": \"x\"}\n  ],\n"));
        assertTrue(json.contains("  \"notifications\": []\n}\n"));
    }
}
