package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Before;
import org.junit.Test;

public class GattSessionTest {

    private static final long TIMEOUT_MS = 8000;
    private static final String CHAR_A = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";
    private static final String CHAR_B = "00002a00-0000-1000-8000-00805f9b34fb";

    private final FakeScheduler scheduler = new FakeScheduler();
    private final FakeTransport transport = new FakeTransport();
    private final RecordingListener listener = new RecordingListener();

    private GattSession session;

    @Before
    public void setUp() {
        session = new GattSession(transport, TIMEOUT_MS, scheduler, listener);
    }

    /** Drives the happy path to a connected, discovered session with a 247 byte MTU. */
    private void connectAndDiscover() {
        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);
        session.mtuChanged(247, GattSession.GATT_SUCCESS);
        session.servicesDiscovered(GattSession.GATT_SUCCESS);
        transport.calls.clear();
        listener.logs.clear();
        listener.messages.clear();
    }

    @Test
    public void connectingRequestsMtuThenDiscoveryInOrder() {
        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);

        assertEquals(Arrays.asList("requestMtu 517"), transport.calls);
        assertEquals("Connected · negotiating MTU", session.status());
        assertEquals(GattSession.DEFAULT_MTU, session.mtu());
        assertTrue(session.isConnected());

        session.mtuChanged(247, GattSession.GATT_SUCCESS);

        assertEquals(Arrays.asList("requestMtu 517", "discoverServices"), transport.calls);
    }

    @Test
    public void negotiatedMtuRaisesThePayloadLimitAndDiscoveryCompletes() {
        connectAndDiscover();

        assertEquals(247, session.mtu());
        assertEquals(244, session.payloadLimit());
        assertEquals("Connected · GATT services discovered", session.status());
    }

    @Test
    public void failedMtuRequestStillLetsDiscoveryRun() {
        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);

        session.mtuChanged(0, 1);

        assertEquals(Arrays.asList("requestMtu 517", "discoverServices"), transport.calls);
        assertEquals(GattSession.DEFAULT_MTU, session.mtu());
        assertTrue(listener.messages.get(0).startsWith("request mtu 517 failed: MTU request failed (1)"));

        session.servicesDiscovered(GattSession.GATT_SUCCESS);
        assertEquals("Connected · GATT services discovered", session.status());
    }

    @Test
    public void disconnectFailsPendingWorkAndNothingQueuedStarts() {
        connectAndDiscover();
        assertTrue(session.readCharacteristic(CHAR_A));
        assertTrue(session.readCharacteristic(CHAR_B));

        session.disconnect("disconnected by user");

        assertEquals(Arrays.asList("readCharacteristic " + CHAR_A), transport.calls);
        assertTrue(listener.messages.get(0).startsWith("read 6b1d0002 failed: disconnected by user"));
        assertEquals(GattSession.DEFAULT_MTU, session.mtu());
        assertFalse(session.isConnected());

        assertFalse(session.readCharacteristic(CHAR_A));
        assertEquals(Arrays.asList("readCharacteristic " + CHAR_A), transport.calls);
    }

    @Test
    public void readCompletesOnlyForTheCharacteristicThatWasRequested() {
        connectAndDiscover();
        session.readCharacteristic(CHAR_A);

        session.characteristicRead(CHAR_B, GattSession.GATT_SUCCESS);

        assertTrue(listener.logs.contains("Ignored unmatched read result for " + CHAR_B + "."));

        session.characteristicRead(CHAR_A, GattSession.GATT_SUCCESS);
        assertTrue(listener.logs.contains("read 6b1d0002 complete: value received"));
        assertFalse(listener.logs.contains("Ignored unmatched read result for " + CHAR_A + "."));
    }

    @Test
    public void writeRejectsPayloadsOverMtuMinusThree() {
        connectAndDiscover(); // 244 byte payload limit

        assertTrue(session.writeCharacteristic(CHAR_A, new byte[244], false));
        assertEquals(Arrays.asList("writeCharacteristic " + CHAR_A + " 244 bytes"), transport.calls);

        assertFalse(session.writeCharacteristic(CHAR_A, new byte[245], false));
        assertTrue(listener.messages.contains("Too long for the current MTU: max 244 bytes."));
        assertEquals(1, transport.calls.size());
    }

    @Test
    public void writeThatTheStackRejectsFailsTheOperation() {
        connectAndDiscover();
        transport.writeResult = false;

        assertTrue(session.writeCharacteristic(CHAR_B, new byte[] {1, 2}, true));

        assertTrue(listener.messages.get(0).startsWith("write 00002a00 failed: write rejected"));
        assertEquals(Arrays.asList("writeCharacteristic " + CHAR_B + " 2 bytes no-response"), transport.calls);
    }

    @Test
    public void subscribeEnablesNotificationsBeforeWritingTheCccd() {
        connectAndDiscover();

        assertTrue(session.subscribe(CHAR_A, false));

        assertEquals(Arrays.asList(
                "setNotificationsEnabled " + CHAR_A + " true",
                "writeClientConfiguration " + CHAR_A + " 01 00"), transport.calls);
    }

    @Test
    public void subscribeForAnIndicatingCharacteristicWritesTheIndicationValue() {
        connectAndDiscover();

        assertTrue(session.subscribe(CHAR_A, true));

        assertEquals(Arrays.asList(
                "setNotificationsEnabled " + CHAR_A + " true",
                "writeClientConfiguration " + CHAR_A + " 02 00"), transport.calls);
    }

    @Test
    public void missingCccdFailsTheSubscription() {
        connectAndDiscover();
        transport.cccdResult = false;

        assertTrue(session.subscribe(CHAR_A, false));

        assertTrue(listener.messages.get(0).startsWith("subscribe 6b1d0002 failed: no standard CCCD descriptor"));
    }

    @Test
    public void operationsWithoutAConnectionNeverReachTheTransport() {
        assertFalse(session.readCharacteristic(CHAR_A));
        assertFalse(session.writeCharacteristic(CHAR_A, new byte[] {1}, false));
        assertFalse(session.subscribe(CHAR_A, false));

        assertTrue(transport.calls.isEmpty());
        assertEquals("Connect to a BLE device first.", listener.messages.get(0));
    }

    @Test
    public void invalidUuidIsRejectedWithoutTouchingTheTransport() {
        connectAndDiscover();

        assertFalse(session.readCharacteristic("not-a-uuid"));

        assertTrue(transport.calls.isEmpty());
        assertEquals("Invalid characteristic UUID.", listener.messages.get(0));
    }

    @Test
    public void operationThatNeverAnswersTimesOut() {
        connectAndDiscover();
        session.readCharacteristic(CHAR_A);

        scheduler.fire();

        assertTrue(listener.messages.get(0).startsWith("read 6b1d0002 failed: timed out after 8s"));
    }

    @Test
    public void connectionErrorAbortsWorkAndResetsMtu() {
        connectAndDiscover();
        session.readCharacteristic(CHAR_A);

        session.connectionStateChanged(133, false);

        assertEquals("GATT error 133", session.status());
        assertEquals(GattSession.DEFAULT_MTU, session.mtu());
        assertFalse(session.isConnected());
        assertTrue(listener.messages.get(0).startsWith("read 6b1d0002 failed: connection error 133"));
    }

    @Test
    public void descriptorResultWithoutAPendingSubscriptionIsIgnored() {
        connectAndDiscover();

        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);

        assertTrue(listener.logs.contains("Ignored unmatched descriptor result for " + CHAR_A + "."));
    }

    @Test
    public void connectionAttemptFailureIsVisibleWithoutAConnection() {
        session.beginConnecting();
        assertEquals("Connecting…", session.status());

        session.connectionAttemptFailed();

        assertEquals("Connection failed", session.status());
        assertFalse(session.isConnected());
    }

    private static final class FakeScheduler implements GattOperationQueue.Scheduler {
        final List<Runnable> tasks = new ArrayList<>();

        @Override
        public void schedule(Runnable task, long delayMs) {
            tasks.add(task);
        }

        @Override
        public void cancel(Runnable task) {
            tasks.remove(task);
        }

        void fire() {
            List<Runnable> copy = new ArrayList<>(tasks);
            tasks.clear();
            for (Runnable task : copy) {
                task.run();
            }
        }
    }

    private static final class FakeTransport implements GattTransport {
        final List<String> calls = new ArrayList<>();
        boolean mtuResult = true;
        boolean discoverResult = true;
        boolean readResult = true;
        boolean writeResult = true;
        boolean notifyResult = true;
        boolean cccdResult = true;

        @Override
        public boolean requestMtu(int mtu) {
            calls.add("requestMtu " + mtu);
            return mtuResult;
        }

        @Override
        public boolean discoverServices() {
            calls.add("discoverServices");
            return discoverResult;
        }

        @Override
        public boolean readCharacteristic(String characteristicUuid) {
            calls.add("readCharacteristic " + characteristicUuid);
            return readResult;
        }

        @Override
        public boolean writeCharacteristic(String characteristicUuid, byte[] value, boolean withoutResponse) {
            calls.add("writeCharacteristic " + characteristicUuid + " " + value.length + " bytes"
                    + (withoutResponse ? " no-response" : ""));
            lastWritten = value;
            return writeResult;
        }

        @Override
        public boolean setNotificationsEnabled(String characteristicUuid, boolean enabled) {
            calls.add("setNotificationsEnabled " + characteristicUuid + " " + enabled);
            return notifyResult;
        }

        @Override
        public boolean writeClientConfiguration(String characteristicUuid, byte[] value) {
            calls.add("writeClientConfiguration " + characteristicUuid + " " + hex(value));
            return cccdResult;
        }

        byte[] lastWritten;

        private static String hex(byte[] value) {
            StringBuilder out = new StringBuilder();
            for (byte b : value) {
                if (out.length() > 0) {
                    out.append(' ');
                }
                out.append(String.format(java.util.Locale.US, "%02X", b));
            }
            return out.toString();
        }
    }

    private static final class RecordingListener implements GattSession.Listener {
        final List<String> logs = new ArrayList<>();
        final List<String> messages = new ArrayList<>();
        int stateChanges;

        @Override
        public void onLog(String message) {
            logs.add(message);
        }

        @Override
        public void onStateChanged() {
            stateChanges++;
        }

        @Override
        public void onMessage(String message) {
            messages.add(message);
        }
    }
}
