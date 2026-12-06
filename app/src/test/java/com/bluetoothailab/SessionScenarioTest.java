package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.json.JSONObject;

/**
 * Drives a whole session through {@link GattSession} with a fake transport, exactly the way
 * MainActivity does, and asserts the CSV and JSON text a save would produce.
 *
 * <p>The unit tests pin one class at a time; this pins the composition — the order the session logs
 * things, the values it forwards, and how the exporters lay them out. Log timestamps are the app's
 * job, so the harness stamps them from a fixed clock to make the expected text exact.
 */
public class SessionScenarioTest {

    private static final long OPERATION_TIMEOUT_MS = 8000;
    private static final long CONNECT_TIMEOUT_MS = 15000;

    /** 2026-12-06T09:30:00Z, so the clock column reads 09:30:00 and does not depend on the machine. */
    private static final long BASE = 1796549400000L;
    private static final long LAST_SEEN = BASE + 240_000L;      // 09:34:00
    private static final long FIRST_VALUE = BASE + 300_000L;    // 09:35:00

    private static final String PACKAGE = "com.bluetoothailab";
    private static final String VERSION = "1.0.0";
    private static final String EXPORTED_AT = "2026-12-06T09:40:00Z";
    private static final String DEVICE_NAME = "BluetoothAILab-ESP32";
    private static final String ADDRESS = "A4:CF:12:34:56:78";
    private static final String SERVICE = "6b1d0000-9a4f-4d1c-8a3e-2f7c5d6e8b01";
    private static final String STATE_CHAR = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";

    private TimeZone originalZone;

    @Before
    public void useUtcSoTheExpectedTextIsExact() {
        originalZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @After
    public void restoreTimeZone() {
        TimeZone.setDefault(originalZone);
    }

    @Test
    public void aSubscribedSessionExportsTheExactCsvAndJson() {
        Harness h = new Harness();
        h.connectAndDiscover();
        h.session.subscribe(STATE_CHAR, false);
        h.session.descriptorWrite(STATE_CHAR, GattSession.GATT_SUCCESS);
        h.session.notification(STATE_CHAR, "LED ON".getBytes());

        String expectedCsv =
                SessionExport.CSV_HEADER + "\n"
                        + "device,BLE," + DEVICE_NAME + "," + ADDRESS + ",-52," + SERVICE
                        + ",2026-12-06T09:34:00Z,,,,\n"
                        + "notification,notify," + DEVICE_NAME + "," + ADDRESS + ",,,,09:35:00,,"
                        + STATE_CHAR + ",4C 45 44 20 4F 4E\n"
                        + "log,,,,,,,09:30:00,GATT connected; requesting MTU.,,\n"
                        + "log,,,,,,,09:30:01,GATT request mtu 517 started.,,\n"
                        + "log,,,,,,,09:30:02,GATT discover services queued behind request mtu 517.,,\n"
                        + "log,,,,,,,09:30:03,GATT MTU negotiated: 247 bytes (244 usable).,,\n"
                        + "log,,,,,,,09:30:04,GATT request mtu 517 complete: MTU 247,,\n"
                        + "log,,,,,,,09:30:05,GATT discover services started.,,\n"
                        + "log,,,,,,,09:30:06,GATT Connected · GATT services discovered,,\n"
                        + "log,,,,,,,09:30:07,GATT discover services complete: services discovered,,\n"
                        + "log,,,,,,,09:30:08,GATT subscribe 6b1d0002 started.,,\n"
                        + "log,,,,,,,09:30:09,GATT Notification subscription requested for " + STATE_CHAR + ",,\n"
                        + "log,,,,,,,09:30:10,GATT subscribe 6b1d0002 complete: descriptor written,,\n";
        assertEquals(expectedCsv, csv(h));

        String expectedJson =
                "{\n"
                        + "  \"app\": \"Bluetooth AI Lab\",\n"
                        + "  \"package\": \"" + PACKAGE + "\",\n"
                        + "  \"version\": \"" + VERSION + "\",\n"
                        + "  \"exportedAt\": \"" + EXPORTED_AT + "\",\n"
                        + "  \"deviceCount\": 1,\n"
                        + "  \"notificationCount\": 1,\n"
                        + "  \"notificationStats\": {\"count\": 1, \"spanMillis\": 0, \"valuesPerSecond\": 0.00,"
                        + " \"minIntervalMillis\": 0, \"medianIntervalMillis\": 0.00, \"maxIntervalMillis\": 0,"
                        + " \"byCharacteristic\": [{\"characteristic\": \"" + STATE_CHAR + "\", \"count\": 1}]},\n"
                        + "  \"devices\": [\n"
                        + "    {\"source\": \"BLE\", \"name\": \"" + DEVICE_NAME + "\", \"address\": \""
                        + ADDRESS + "\", \"rssiDbm\": -52, \"advertisedServices\": [\"" + SERVICE
                        + "\"], \"lastSeen\": \"2026-12-06T09:34:00Z\"}\n"
                        + "  ],\n"
                        + "  \"activityLog\": [\n"
                        + "    {\"time\": \"09:30:00\", \"message\": \"GATT connected; requesting MTU.\"},\n"
                        + "    {\"time\": \"09:30:01\", \"message\": \"GATT request mtu 517 started.\"},\n"
                        + "    {\"time\": \"09:30:02\", \"message\": \"GATT discover services queued behind request mtu 517.\"},\n"
                        + "    {\"time\": \"09:30:03\", \"message\": \"GATT MTU negotiated: 247 bytes (244 usable).\"},\n"
                        + "    {\"time\": \"09:30:04\", \"message\": \"GATT request mtu 517 complete: MTU 247\"},\n"
                        + "    {\"time\": \"09:30:05\", \"message\": \"GATT discover services started.\"},\n"
                        + "    {\"time\": \"09:30:06\", \"message\": \"GATT Connected · GATT services discovered\"},\n"
                        + "    {\"time\": \"09:30:07\", \"message\": \"GATT discover services complete: services discovered\"},\n"
                        + "    {\"time\": \"09:30:08\", \"message\": \"GATT subscribe 6b1d0002 started.\"},\n"
                        + "    {\"time\": \"09:30:09\", \"message\": \"GATT Notification subscription requested for "
                        + STATE_CHAR + "\"},\n"
                        + "    {\"time\": \"09:30:10\", \"message\": \"GATT subscribe 6b1d0002 complete: descriptor written\"}\n"
                        + "  ],\n"
                        + "  \"notifications\": [\n"
                        + "    {\"time\": \"2026-12-06T09:35:00Z\", \"characteristic\": \"" + STATE_CHAR
                        + "\", \"type\": \"notify\", \"valueHex\": \"4C 45 44 20 4F 4E\", \"length\": 6}\n"
                        + "  ]\n"
                        + "}\n";
        assertEquals(expectedJson, json(h));
    }

    @Test
    public void aDropAndReconnectExportsBothValuesAndForgetsTheSubscription() throws Exception {
        Harness h = new Harness();
        h.connectAndDiscover();
        h.session.subscribe(STATE_CHAR, true);
        h.session.descriptorWrite(STATE_CHAR, GattSession.GATT_SUCCESS);
        h.session.notification(STATE_CHAR, "ON".getBytes());

        h.session.connectionStateChanged(GattSession.GATT_SUCCESS, false);
        assertEquals("Reconnecting… (1/2)", h.session.status());
        h.fire(); // the retry delay elapses: the host is asked to open the link again
        assertEquals(2, h.connectRequests);
        h.session.connectionStateChanged(GattSession.GATT_SUCCESS, true);
        h.session.mtuChanged(GattSession.MAX_MTU, GattSession.GATT_SUCCESS);
        h.session.servicesDiscovered(GattSession.GATT_SUCCESS);
        assertFalse("a reconnect forgets the CCCD state", h.session.isSubscribed(STATE_CHAR));
        h.session.notification(STATE_CHAR, "OFF".getBytes());

        String csv = csv(h);
        List<String> rows = lines(csv);
        for (String row : rows) {
            assertEquals("expected 11 columns in: " + row, 11, row.split(",", -1).length);
        }
        List<String> first = Arrays.asList(rows.get(2).split(",", -1));
        List<String> second = Arrays.asList(rows.get(3).split(",", -1));
        assertEquals("indicate", first.get(1));
        assertEquals("4F 4E", first.get(10));
        assertEquals("notify", second.get(1));
        assertEquals("4F 46 46", second.get(10));
        assertTrue(csv.contains(",09:30:12,GATT reconnect 1/2 in 2s: connection lost.,,"));
        assertEquals(2, h.notifications.size());

        JSONObject json = new JSONObject(json(h));
        assertEquals(2, json.getInt("notificationCount"));
        assertEquals("indicate", json.getJSONArray("notifications").getJSONObject(0).getString("type"));
        assertEquals("4F 4E", json.getJSONArray("notifications").getJSONObject(0).getString("valueHex"));
        assertEquals("notify", json.getJSONArray("notifications").getJSONObject(1).getString("type"));
        assertEquals("4F 46 46", json.getJSONArray("notifications").getJSONObject(1).getString("valueHex"));
        assertEquals(1, json.getInt("deviceCount"));
        JSONObject stats = json.getJSONObject("notificationStats");
        assertEquals(2, stats.getInt("count"));
        assertEquals(1, stats.getJSONArray("byCharacteristic").length());
        assertEquals(2, stats.getJSONArray("byCharacteristic").getJSONObject(0).getInt("count"));
    }

    private static String csv(Harness h) {
        List<SessionExport.Device> devices = Arrays.asList(new SessionExport.Device(
                "BLE", DEVICE_NAME, ADDRESS, -52, SERVICE, SessionExport.iso(LAST_SEEN)));
        List<SessionExport.Notification> notifications = new ArrayList<>();
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss", Locale.US);
        for (NotificationLog.Entry e : h.notifications.entries()) {
            notifications.add(new SessionExport.Notification(e.type(), DEVICE_NAME, ADDRESS,
                    clock.format(new Date(e.at)), e.characteristicUuid, NotificationLog.hex(e.value)));
        }
        return SessionExport.csv(devices, notifications, h.logs);
    }

    private static String json(Harness h) {
        List<SessionJson.Device> devices = Arrays.asList(new SessionJson.Device(
                "BLE", DEVICE_NAME, ADDRESS, -52, Arrays.asList(SERVICE), SessionExport.iso(LAST_SEEN)));
        List<SessionJson.Notification> notifications = new ArrayList<>();
        for (NotificationLog.Entry e : h.notifications.entries()) {
            notifications.add(new SessionJson.Notification(SessionExport.iso(e.at),
                    e.characteristicUuid, e.type(), NotificationLog.hex(e.value), e.value.length));
        }
        return SessionJson.build(PACKAGE, VERSION, EXPORTED_AT, devices, notifications,
                NotificationStats.of(h.notifications.entries()), h.logs);
    }

    /** CSV rows with no quoted fields in this data, so a plain split is enough. */
    private static List<String> lines(String csv) {
        List<String> rows = new ArrayList<>();
        for (String row : csv.split("\n")) {
            if (!row.isEmpty()) {
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * The host side of a session: opens the link when asked, schedules work by hand, collects the
     * activity log the way MainActivity does, and keeps notifications in a {@link NotificationLog}.
     */
    private static final class Harness implements GattSession.Listener, GattOperationQueue.Scheduler {
        final GattSession session = new GattSession(new FakeTransport(), OPERATION_TIMEOUT_MS,
                CONNECT_TIMEOUT_MS, this, this);
        final List<String> logs = new ArrayList<>();
        final NotificationLog notifications = new NotificationLog();
        final List<Runnable> tasks = new ArrayList<>();
        int connectRequests;
        private int stamps;

        /** Drives the happy path to a connected session with a 247 byte MTU and services discovered. */
        void connectAndDiscover() {
            session.connect();
            session.connectionStateChanged(GattSession.GATT_SUCCESS, true);
            session.mtuChanged(247, GattSession.GATT_SUCCESS);
            session.servicesDiscovered(GattSession.GATT_SUCCESS);
        }

        void fire() {
            List<Runnable> copy = new ArrayList<>(tasks);
            tasks.clear();
            for (Runnable task : copy) {
                task.run();
            }
        }

        @Override
        public void schedule(Runnable task, long delayMs) {
            tasks.add(task);
        }

        @Override
        public void cancel(Runnable task) {
            tasks.remove(task);
        }

        /** The app timestamps each line; here it is a fixed clock so the expected export is exact. */
        @Override
        public void onLog(String message) {
            logs.add(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(BASE + stamps++ * 1000L))
                    + "  GATT " + message);
        }

        @Override
        public void onStateChanged() {
        }

        @Override
        public void onMessage(String message) {
        }

        @Override
        public void onConnectRequested() {
            connectRequests++;
        }

        @Override
        public void onConnectTimedOut() {
        }

        @Override
        public void onNotification(String characteristicUuid, byte[] value, boolean indication) {
            notifications.add(FIRST_VALUE + (notifications.size() * 60_000L),
                    characteristicUuid, value, indication);
        }
    }

    private static final class FakeTransport implements GattTransport {
        @Override
        public boolean requestMtu(int mtu) {
            return true;
        }

        @Override
        public boolean discoverServices() {
            return true;
        }

        @Override
        public boolean readCharacteristic(String characteristicUuid) {
            return true;
        }

        @Override
        public boolean writeCharacteristic(String characteristicUuid, byte[] value, boolean withoutResponse) {
            return true;
        }

        @Override
        public boolean setNotificationsEnabled(String characteristicUuid, boolean enabled) {
            return true;
        }

        @Override
        public boolean writeClientConfiguration(String characteristicUuid, byte[] value) {
            return true;
        }
    }
}
