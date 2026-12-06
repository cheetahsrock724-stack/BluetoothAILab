package com.bluetoothailab;

import static org.junit.Assert.assertArrayEquals;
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
    private static final long CONNECT_TIMEOUT_MS = 15000;
    private static final String CHAR_A = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";
    private static final String BATTERY_CHAR = "00002a19-0000-1000-8000-00805f9b34fb";
    private static final String CCCD = "00002902-0000-1000-8000-00805f9b34fb";
    private static final String USER_DESCRIPTOR = "00002901-0000-1000-8000-00805f9b34fb";
    private static final String UNNAMED_UUID = "0000ff00-0000-1000-8000-00805f9b34fb";
    private static final String PLX_CHAR = "00002a5f-0000-1000-8000-00805f9b34fb";
    private static final String CHAR_B = "00002a00-0000-1000-8000-00805f9b34fb";

    private final FakeScheduler scheduler = new FakeScheduler();
    private final FakeTransport transport = new FakeTransport();
    private final RecordingListener listener = new RecordingListener();

    private GattSession session;

    @Before
    public void setUp() {
        session = new GattSession(transport, TIMEOUT_MS, CONNECT_TIMEOUT_MS, scheduler, listener);
    }

    /** Drives the happy path to a connected, discovered session with a 247 byte MTU. */
    private void connectAndDiscover() {
        session.connect();
        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);
        session.mtuChanged(247, GattSession.GATT_SUCCESS);
        session.servicesDiscovered(GattSession.GATT_SUCCESS);
        transport.calls.clear();
        transport.writes.clear();
        listener.logs.clear();
        listener.messages.clear();
    }

    private boolean hasLog(String text) {
        for (String log : listener.logs) {
            if (log.contains(text)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void connectAsksTheHostToOpenAConnection() {
        session.connect();

        assertEquals(1, listener.connectRequests);
        assertEquals("Connecting…", session.status());
        assertTrue(scheduler.delays.contains(CONNECT_TIMEOUT_MS));
        assertFalse("a first attempt is not a retry", session.isRetrying());
    }

    @Test
    public void connectThatNeverCallsBackTimesOutAndAsksAgain() {
        session.connect();

        scheduler.fire(); // connection attempt timeout

        assertEquals(1, listener.timeouts);
        assertEquals("Reconnecting… (1/2)", session.status());
        assertTrue(hasLog("connection attempt timed out after 15s"));
        assertFalse(session.isConnected());

        scheduler.fire(); // reconnect delay elapses

        assertEquals(2, listener.connectRequests);
    }

    @Test
    public void reconnectGivesUpAfterTheConfiguredAttempts() {
        session.connect();

        scheduler.fire(); // attempt 1 timeout
        scheduler.fire(); // attempt 2
        scheduler.fire(); // attempt 2 timeout
        scheduler.fire(); // attempt 3
        scheduler.fire(); // attempt 3 timeout

        assertEquals(1 + GattSession.MAX_RECONNECT_ATTEMPTS, listener.connectRequests);
        assertEquals("Disconnected · reconnect failed", session.status());
        assertTrue(hasLog("reconnect failed after 2 attempt(s)"));
    }

    @Test
    public void successfulConnectionCancelsTheConnectTimeout() {
        session.connect();

        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);

        assertEquals("Connected · negotiating MTU", session.status());
        assertFalse(scheduler.delays.subList(scheduler.delays.size() - 1, scheduler.delays.size())
                .contains(CONNECT_TIMEOUT_MS));

        scheduler.fire(); // a GATT operation timeout, not a reconnect

        assertEquals(1, listener.connectRequests);
        assertFalse(session.status().startsWith("Reconnecting"));
    }

    @Test
    public void unexpectedDisconnectRequestsAReconnectAfterADelay() {
        connectAndDiscover();

        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);

        assertEquals("Reconnecting… (1/2)", session.status());
        assertFalse(session.isConnected());
        assertTrue(scheduler.delays.contains(GattSession.RECONNECT_DELAY_MS));

        scheduler.fire();

        assertEquals(2, listener.connectRequests);
    }

    @Test
    public void aSuccessfulReconnectResetsTheAttemptCount() {
        connectAndDiscover();
        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);
        scheduler.fire(); // retry attempt starts

        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);
        assertEquals("Connected · negotiating MTU", session.status());

        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);
        assertEquals("Reconnecting… (1/2)", session.status());
    }

    @Test
    public void userDisconnectDoesNotReconnect() {
        connectAndDiscover();

        session.disconnect("disconnected by user");
        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);

        assertEquals("Disconnected", session.status());
        assertEquals(1, listener.connectRequests);
        assertEquals(0, scheduler.size());
    }

    @Test
    public void connectionErrorSchedulesAReconnect() {
        session.connect();

        session.connectionStateChanged(133, false);

        assertEquals("Reconnecting… (1/2)", session.status());
        assertTrue(hasLog("connection error 133"));
        assertFalse(session.isConnected());
    }

    @Test
    public void attemptThatCannotStartIsRetried() {
        session.connect();

        session.connectionAttemptFailed();

        assertEquals("Reconnecting… (1/2)", session.status());
        assertTrue(hasLog("connection attempt failed: connect request rejected"));
    }

    @Test
    public void clearStopsAPendingReconnect() {
        connectAndDiscover();
        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);
        assertEquals(1, scheduler.size());

        session.clear();
        scheduler.fire();

        assertEquals(0, scheduler.size());
        assertEquals(1, listener.connectRequests);
    }

    @Test
    public void connectingRequestsMtuThenDiscoveryInOrder() {
        session.connect();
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
        session.connect();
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

        assertTrue(listener.logs.contains("Ignored unmatched read result for Device Name."));

        session.characteristicRead(CHAR_A, GattSession.GATT_SUCCESS);
        assertTrue(listener.logs.contains("read 6b1d0002 complete: value received"));
        assertFalse(listener.logs.contains("Ignored unmatched read result for 6b1d0002."));
    }

    @Test
    public void writeAtThePayloadLimitStaysOneWrite() {
        connectAndDiscover(); // 244 byte payload limit

        assertTrue(session.writeCharacteristic(CHAR_A, new byte[244], false));

        assertEquals(Arrays.asList("writeCharacteristic " + CHAR_A + " 244 bytes"), transport.calls);
        session.characteristicWrite(CHAR_A, GattSession.GATT_SUCCESS);
        assertFalse(hasLog("chunk"));
        assertEquals(1, transport.writes.size());
    }

    @Test
    public void writeOverThePayloadLimitIsSplitAndEachChunkWaitsForTheLast() {
        connectAndDiscover();
        session.mtuChanged(GattSession.DEFAULT_MTU, GattSession.GATT_SUCCESS); // 20 byte limit
        transport.calls.clear();
        byte[] payload = new byte[45];
        for (int i = 0; i < payload.length; i++) {
            payload[i] = (byte) i;
        }

        assertTrue(session.writeCharacteristic(CHAR_A, payload, false));

        assertEquals(1, transport.writes.size());
        assertEquals(20, transport.writes.get(0).length);
        assertTrue(hasLog("write 6b1d0002 split into 3 chunks of at most 20 bytes at MTU 23."));
        assertTrue(hasLog("write 6b1d0002 chunk 1/3 started."));

        session.characteristicWrite(CHAR_A, GattSession.GATT_SUCCESS);
        session.characteristicWrite(CHAR_A, GattSession.GATT_SUCCESS);
        session.characteristicWrite(CHAR_A, GattSession.GATT_SUCCESS);

        assertEquals(3, transport.writes.size());
        assertEquals(20, transport.writes.get(1).length);
        assertEquals(5, transport.writes.get(2).length);
        assertEquals((byte) 20, transport.writes.get(1)[0]);
        assertEquals((byte) 40, transport.writes.get(2)[0]);
        assertTrue(hasLog("write 6b1d0002 sent in 3 chunks."));
    }

    @Test
    public void aFailedChunkDropsTheRestOfThePayload() {
        connectAndDiscover();
        session.mtuChanged(GattSession.DEFAULT_MTU, GattSession.GATT_SUCCESS);

        assertTrue(session.writeCharacteristic(CHAR_A, new byte[45], false));
        session.characteristicWrite(CHAR_A, GattSession.GATT_SUCCESS); // chunk 1 confirmed
        assertEquals(2, transport.writes.size());

        session.characteristicWrite(CHAR_A, 3); // chunk 2 fails

        assertEquals(2, transport.writes.size());
        assertTrue(hasLog("write 6b1d0002 chunk 2/3 failed: write failed (3)"));
        assertTrue(listener.messages.get(0).startsWith("write 6b1d0002 chunk 2/3 failed: write failed (3)"));

        assertTrue(session.writeCharacteristic(CHAR_A, new byte[2], false));
        assertEquals(3, transport.writes.size());
    }

    @Test
    public void aRejectedChunkDoesNotBlockTheCharacteristic() {
        connectAndDiscover();
        session.mtuChanged(GattSession.DEFAULT_MTU, GattSession.GATT_SUCCESS);
        transport.writeResult = false;

        assertTrue(session.writeCharacteristic(CHAR_A, new byte[45], false));
        assertEquals(1, transport.writes.size());
        transport.writeResult = true;

        assertTrue("a rejected first chunk must release the characteristic",
                session.writeCharacteristic(CHAR_A, new byte[45], false));
        assertEquals(2, transport.writes.size());
    }

    @Test
    public void aSplitWriteCannotBeRestartedOnTheSameCharacteristic() {
        connectAndDiscover();
        session.mtuChanged(GattSession.DEFAULT_MTU, GattSession.GATT_SUCCESS);

        assertTrue(session.writeCharacteristic(CHAR_A, new byte[45], false));
        assertFalse(session.writeCharacteristic(CHAR_A, new byte[45], false));

        assertTrue(listener.messages.get(0).contains("still in progress"));
        assertTrue(session.writeCharacteristic(CHAR_B, new byte[2], false));
    }

    @Test
    public void aReconnectDoesNotResumeAHalfSentPayload() {
        connectAndDiscover();
        session.mtuChanged(GattSession.DEFAULT_MTU, GattSession.GATT_SUCCESS);
        assertTrue(session.writeCharacteristic(CHAR_A, new byte[45], false)); // chunk 1 in flight

        session.connectionStateChanged(GattSession.GATT_SUCCESS, false); // the link drops
        scheduler.fire();                                               // retry delay elapses
        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);  // a new link is up
        transport.writes.clear();

        session.characteristicWrite(CHAR_A, GattSession.GATT_SUCCESS); // stale confirmation

        assertTrue("no chunk of the old payload may be sent on the new link", transport.writes.isEmpty());
    }

    @Test
    public void splitCutsPayloadsAtTheLimit() {
        List<byte[]> chunks = GattSession.split(new byte[] {1, 2, 3, 4, 5}, 2);

        assertEquals(3, chunks.size());
        assertArrayEquals(new byte[] {1, 2}, chunks.get(0));
        assertArrayEquals(new byte[] {3, 4}, chunks.get(1));
        assertArrayEquals(new byte[] {5}, chunks.get(2));
        assertEquals(1, GattSession.split(new byte[0], 20).size());
    }

    @Test
    public void writeThatTheStackRejectsFailsTheOperation() {
        connectAndDiscover();
        transport.writeResult = false;

        assertTrue(session.writeCharacteristic(CHAR_B, new byte[] {1, 2}, true));

        assertTrue(listener.messages.get(0).startsWith("write Device Name failed: write rejected"));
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
    public void connectionErrorAbortsPendingWorkAndResetsMtu() {
        connectAndDiscover();
        session.readCharacteristic(CHAR_A);

        session.connectionStateChanged(133, false);

        assertEquals(GattSession.DEFAULT_MTU, session.mtu());
        assertFalse(session.isConnected());
        assertTrue(listener.messages.get(0).startsWith("read 6b1d0002 failed: connection error 133"));
    }

    @Test
    public void logLinesNameStandardCharacteristics() {
        connectAndDiscover();

        session.descriptorWrite(BATTERY_CHAR, GattSession.GATT_SUCCESS);

        assertTrue(listener.logs.contains("Ignored unmatched descriptor result for Battery Level."));
    }

    @Test
    public void aDescriptorReadIsItsOwnQueuedOperation() {
        connectAndDiscover();

        assertTrue(session.readDescriptor(CHAR_A, CCCD));
        assertEquals(Arrays.asList("readDescriptor " + CHAR_A + " " + CCCD), transport.calls);

        // A result for another descriptor on the same characteristic must not complete it.
        session.descriptorRead(CHAR_A, USER_DESCRIPTOR, GattSession.GATT_SUCCESS);
        assertEquals(1, transport.calls.size());

        session.descriptorRead(CHAR_A, CCCD, GattSession.GATT_SUCCESS);
        assertTrue(listener.logs.contains("read descriptor Client Characteristic Configuration · 2902 of 6b1d0002 complete: value received"));
    }

    @Test
    public void aDescriptorResultWithNothingInFlightIsIgnored() {
        connectAndDiscover();

        session.descriptorRead(CHAR_A, USER_DESCRIPTOR, GattSession.GATT_SUCCESS);

        assertTrue(listener.logs.contains(
                "Ignored unmatched descriptor read result for Characteristic User Descriptor · 2901 of 6b1d0002."));
    }

    @Test
    public void everySessionMessageUsesTheAppLabel() {
        connectAndDiscover();

        session.subscribe(PLX_CHAR, false);
        session.descriptorWrite(PLX_CHAR, GattSession.GATT_SUCCESS);
        session.unsubscribe(PLX_CHAR);
        session.descriptorWrite(PLX_CHAR, GattSession.GATT_SUCCESS);
        session.characteristicRead(BATTERY_CHAR, GattSession.GATT_SUCCESS);

        assertTrue(listener.logs.contains("Notification subscription requested for PLX Continuous Measurement"));
        assertTrue(listener.logs.contains("Unsubscribe requested for PLX Continuous Measurement"));
        assertTrue("an unmatched read names the characteristic too",
                listener.logs.contains("Ignored unmatched read result for Battery Level."));
    }

    @Test
    public void anUuidMissingFromTheTablesLogsItsShortForm() {
        connectAndDiscover();

        session.descriptorWrite(UNNAMED_UUID, GattSession.GATT_SUCCESS);

        assertTrue(listener.logs.contains("Ignored unmatched descriptor result for ff00."));
    }

    @Test
    public void descriptorResultWithoutAPendingSubscriptionIsIgnored() {
        connectAndDiscover();

        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);

        assertTrue(listener.logs.contains("Ignored unmatched descriptor result for 6b1d0002."));
    }

    @Test
    public void closingTheAbandonedLinkDoesNotConsumeAnotherAttempt() {
        session.connect();
        scheduler.fire(); // attempt timeout schedules retry 1

        session.connectionStateChanged(GattSession.GATT_SUCCESS, false); // the abandoned link reports in

        assertEquals("Reconnecting… (1/2)", session.status());
        assertEquals(1, listener.connectRequests);
        assertTrue(hasLog("abandoned link closed"));

        scheduler.fire(); // the retry delay still elapses

        assertEquals(2, listener.connectRequests);
    }

    @Test
    public void subscriptionIsRecordedOnlyAfterTheCccdWriteSucceeds() {
        connectAndDiscover();

        session.subscribe(CHAR_A, false);
        assertFalse(session.isSubscribed(CHAR_A));

        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);

        assertTrue(session.isSubscribed(CHAR_A));
        assertFalse(session.isIndication(CHAR_A));
    }

    @Test
    public void failedCccdWriteLeavesTheCharacteristicUnsubscribed() {
        connectAndDiscover();
        session.subscribe(CHAR_A, true);

        session.descriptorWrite(CHAR_A, 3);

        assertFalse(session.isSubscribed(CHAR_A));
        assertTrue(listener.messages.get(0).startsWith("subscribe 6b1d0002 failed: descriptor write failed (3)"));
    }

    @Test
    public void unsubscribeClearsTheCccdAndForgetsTheSubscription() {
        connectAndDiscover();
        session.subscribe(CHAR_A, true);
        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);
        transport.calls.clear();

        assertTrue(session.unsubscribe(CHAR_A));

        assertEquals(Arrays.asList(
                "setNotificationsEnabled " + CHAR_A + " false",
                "writeClientConfiguration " + CHAR_A + " 00 00"), transport.calls);
        assertTrue(session.isSubscribed(CHAR_A));

        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);

        assertFalse(session.isSubscribed(CHAR_A));
    }

    @Test
    public void notificationIsForwardedWithItsKind() {
        connectAndDiscover();
        session.subscribe(CHAR_A, true);
        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);

        session.notification(CHAR_A, new byte[] {0x4F, 0x4E});

        assertEquals(Arrays.asList(CHAR_A + " 4F 4E indicate"), listener.notifications);
    }

    @Test
    public void notificationWithoutASubscriptionIsForwardedAsNotify() {
        connectAndDiscover();

        session.notification(CHAR_B, new byte[] {0x01});

        assertEquals(Arrays.asList(CHAR_B + " 01 notify"), listener.notifications);
    }

    @Test
    public void subscriptionsAreExposedSoTheyCanBeRearmed() {
        connectAndDiscover();
        assertTrue(session.subscriptions().isEmpty());

        session.subscribe(CHAR_A, true);
        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);

        assertEquals(1, session.subscriptions().size());
        assertTrue(session.subscriptions().get(CHAR_A));

        session.unsubscribe(CHAR_A);
        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);

        assertTrue(session.subscriptions().isEmpty());
    }

    @Test
    public void disconnectingForgetsSubscriptions() {
        connectAndDiscover();
        session.subscribe(CHAR_A, false);
        session.descriptorWrite(CHAR_A, GattSession.GATT_SUCCESS);
        assertTrue(session.isSubscribed(CHAR_A));

        session.disconnect("disconnected by user");

        assertFalse(session.isSubscribed(CHAR_A));
    }

    @Test
    public void retryingIsReportedWhileAnAttemptIsPending() {
        connectAndDiscover();
        assertFalse(session.isRetrying());

        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);
        assertTrue(session.isRetrying());

        scheduler.fire(); // the delayed attempt starts
        assertTrue("a retried attempt in flight still counts as retrying", session.isRetrying());

        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);
        assertFalse(session.isRetrying());
    }

    @Test
    public void selectingAnotherDeviceCancelsARetryAttemptAlreadyInFlight() {
        connectAndDiscover();
        session.connectionStateChanged(GattSession.GATT_SUCCESS, false); // schedules retry 1
        scheduler.fire();                                               // retry attempt now in flight
        assertEquals(2, listener.connectRequests);
        assertTrue(session.isRetrying());

        session.stopRetrying("device selection changed");

        assertFalse(session.isRetrying());
        assertEquals("Disconnected", session.status());
        assertEquals("the host must close the half-open link", 1, listener.timeouts);
        assertEquals(0, scheduler.size());

        // The abandoned link reports success after the cancellation; it must not revive the session.
        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);

        assertFalse(session.isConnected());
        assertEquals("Disconnected", session.status());
        assertTrue(transport.calls.isEmpty());
        assertEquals(2, listener.connectRequests);
    }

    @Test
    public void stopRetryingCancelsThePendingAttempt() {
        connectAndDiscover();
        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);
        assertEquals(1, scheduler.size());

        session.stopRetrying("device selection changed");

        assertFalse(session.isRetrying());
        assertEquals("Disconnected", session.status());
        assertEquals(0, scheduler.size());
        assertTrue(hasLog("automatic reconnect stopped: device selection changed"));

        scheduler.fire();
        assertEquals(1, listener.connectRequests);
    }

    @Test
    public void stoppedRetryDoesNotResumeOnTheLateCallback() {
        connectAndDiscover();
        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);
        session.stopRetrying("device selection changed");

        session.connectionStateChanged(GattSession.GATT_SUCCESS, false);

        assertEquals("Disconnected", session.status());
        assertEquals(0, scheduler.size());
        assertEquals(1, listener.connectRequests);
    }

    private static final class FakeScheduler implements GattOperationQueue.Scheduler {
        final List<Runnable> tasks = new ArrayList<>();
        final List<Long> delays = new ArrayList<>();

        @Override
        public void schedule(Runnable task, long delayMs) {
            tasks.add(task);
            delays.add(delayMs);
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

        int size() {
            return tasks.size();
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
        final List<byte[]> writes = new ArrayList<>();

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
        public boolean readDescriptor(String characteristicUuid, String descriptorUuid) {
            calls.add("readDescriptor " + characteristicUuid + " " + descriptorUuid);
            return readResult;
        }

        @Override
        public boolean writeCharacteristic(String characteristicUuid, byte[] value, boolean withoutResponse) {
            writes.add(value.clone());
            calls.add("writeCharacteristic " + characteristicUuid + " " + value.length + " bytes"
                    + (withoutResponse ? " no-response" : ""));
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
        final List<String> notifications = new ArrayList<>();
        int stateChanges;
        int connectRequests;
        int timeouts;

        @Override
        public void onNotification(String characteristicUuid, byte[] value, boolean indication) {
            notifications.add(characteristicUuid + " " + NotificationLog.hex(value) + (indication ? " indicate" : " notify"));
        }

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

        @Override
        public void onConnectRequested() {
            connectRequests++;
        }

        @Override
        public void onConnectTimedOut() {
            timeouts++;
        }
    }
}
