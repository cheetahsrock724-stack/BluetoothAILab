package com.bluetoothailab;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * GATT session state machine: connection lifecycle, negotiated MTU, and one-at-a-time operations.
 *
 * <p>Deliberately free of Android types. The app backs {@link GattTransport} with a live
 * BluetoothGatt, starts each connection attempt when the session asks for one, and feeds the
 * callback entry points below; tests use a fake transport and drive the same code. A connection
 * attempt that never answers is abandoned after a timeout, and an unexpected drop is retried a
 * bounded number of times.
 */
public final class GattSession {

    public static final int GATT_SUCCESS = 0;
    public static final int DEFAULT_MTU = 23;
    public static final int MAX_MTU = 517;

    /** Values mirror BluetoothGatt.CONNECTION_PRIORITY_HIGH and BluetoothDevice.PHY_LE_2M. */
    public static final int CONNECTION_PRIORITY_HIGH = 1;
    public static final int PHY_LE_2M = 2;

    /** Retries after an unexpected drop, so a flaky link gets a few chances and then gives up. */
    public static final int MAX_RECONNECT_ATTEMPTS = 2;
    public static final long RECONNECT_DELAY_MS = 2000;

    static final byte[] ENABLE_NOTIFICATION = {0x01, 0x00};
    static final byte[] ENABLE_INDICATION = {0x02, 0x00};
    static final byte[] DISABLE_NOTIFICATION = {0x00, 0x00};

    /** Receives log lines, UI refresh requests, messages, and connection lifecycle requests. */
    public interface Listener {
        void onLog(String message);

        void onStateChanged();

        void onMessage(String message);

        /** The session wants a connection attempt started now; the host opens the BluetoothGatt. */
        void onConnectRequested();

        /** An attempt was abandoned (timed out or cancelled); close any half-open link. */
        void onConnectTimedOut();

        /** A notification or indication arrived; indication is true for an indicating characteristic. */
        void onNotification(String characteristicUuid, byte[] value, boolean indication);
    }

    private final GattTransport transport;
    private final GattOperationQueue queue;
    private final GattOperationQueue.Scheduler scheduler;
    private final Listener listener;
    private final long connectTimeoutMs;
    private boolean connected;
    private boolean userDisconnected;
    private boolean highPriorityRequested;
    private boolean twoMPhyRequested;
    private int mtu = DEFAULT_MTU;
    private int reconnectAttempts;
    private String status = "Not connected";
    private Runnable attemptTimeout;
    private Runnable reconnectDelay;
    private boolean attemptAbandoned;
    private boolean attemptIsRetry;
    private boolean retryPending;
    private final Map<String, Boolean> subscriptions = new LinkedHashMap<>();
    private final Map<String, ChunkedWrite> chunkedWrites = new LinkedHashMap<>();
    private final Map<String, Boolean> pendingConfiguration = new LinkedHashMap<>();

    public GattSession(GattTransport transport, long operationTimeoutMs, long connectTimeoutMs,
                       GattOperationQueue.Scheduler scheduler, Listener listener) {
        this.transport = transport;
        this.connectTimeoutMs = connectTimeoutMs;
        this.scheduler = scheduler;
        this.listener = listener;
        this.queue = new GattOperationQueue(operationTimeoutMs, scheduler, new GattOperationQueue.Listener() {
            @Override
            public void onLog(String message) {
                GattSession.this.listener.onLog(message);
            }

            @Override
            public void onFailed(String label, String detail) {
                // A write that times out or is rejected never confirms its chunk, so drop the rest
                // of the payload instead of leaving this characteristic blocked for the session.
                if (label.startsWith("write ")) {
                    chunkedWrites.clear();
                }
                GattSession.this.listener.onMessage(label + " failed: " + detail);
            }
        });
    }

    public boolean isConnected() {
        return connected;
    }

    public String status() {
        return status;
    }

    public int mtu() {
        return mtu;
    }

    public int payloadLimit() {
        return mtu - 3;
    }

    /** Starts a user-initiated session: first attempt now, then bounded retries if it fails. */
    public void connect() {
        highPriorityRequested = false;
        twoMPhyRequested = false;
        userDisconnected = false;
        retryPending = false;
        reconnectAttempts = 0;
        connected = false;
        mtu = DEFAULT_MTU;
        status = "Connecting…";
        listener.onStateChanged();
        startAttempt(false);
    }

    /**
     * Asks for a high-priority link and, where Android supports it, the 2M PHY. Neither is required
     * for the session to work, so a refused request is logged and the read/write path continues.
     * Kept off the serialized operation queue: these are link settings, not GATT requests.
     */
    private void requestTuning() {
        highPriorityRequested = transport.requestConnectionPriority(CONNECTION_PRIORITY_HIGH);
        twoMPhyRequested = transport.requestPhy(PHY_LE_2M, PHY_LE_2M);
    }

    /** From onConnectionStateChange: a non-zero status is an error, otherwise connectedNow is the state. */
    public void connectionStateChanged(int statusCode, boolean connectedNow) {
        chunkedWrites.clear();
        if (attemptAbandoned) {
            // The retry was already handled (scheduled or cancelled); this is only its closed link.
            attemptAbandoned = false;
            attemptIsRetry = false;
            connected = false;
            mtu = DEFAULT_MTU;
            forgetSubscriptions();
            listener.onLog("abandoned link closed (status " + statusCode + ").");
            queue.abort("connection closed");
            listener.onStateChanged();
            return;
        }
        cancel(attemptTimeout);
        attemptTimeout = null;
        cancel(reconnectDelay);
        reconnectDelay = null;
        retryPending = false;
        attemptIsRetry = false;
        forgetSubscriptions();

        if (statusCode != GATT_SUCCESS) {
            connected = false;
            mtu = DEFAULT_MTU;
            listener.onLog("connection error " + statusCode);
            queue.abort("connection error " + statusCode);
            retry("GATT error " + statusCode);
            listener.onStateChanged();
            return;
        }
        if (connectedNow) {
            connected = true;
            reconnectAttempts = 0;
            mtu = DEFAULT_MTU;
            status = "Connected · negotiating MTU";
            listener.onLog("connected; requesting MTU.");
            requestTuning();
            enqueue("mtu", null, "request mtu " + MAX_MTU, new Runnable() {
                @Override
                public void run() {
                    if (!transport.requestMtu(MAX_MTU)) {
                        complete(false, "MTU request rejected");
                    }
                }
            });
            enqueue("discover", null, "discover services", new Runnable() {
                @Override
                public void run() {
                    if (!transport.discoverServices()) {
                        complete(false, "service discovery rejected");
                    }
                }
            });
        } else {
            connected = false;
            mtu = DEFAULT_MTU;
            listener.onLog("disconnected.");
            queue.abort("connection closed");
            if (userDisconnected) {
                status = "Disconnected";
            } else {
                retry("connection lost");
            }
        }
        listener.onStateChanged();
    }

    /** Marks an attempt the host could not even start. */
    public void connectionAttemptFailed() {
        attemptFailed("connect request rejected");
        listener.onStateChanged();
    }

    /** From onMtuChanged. A failed request still lets discovery proceed. */
    public void mtuChanged(int negotiatedMtu, int statusCode) {
        boolean ok = statusCode == GATT_SUCCESS;
        if (ok) {
            mtu = negotiatedMtu;
            status = "Connected · MTU " + negotiatedMtu + " bytes";
            listener.onLog("MTU negotiated: " + negotiatedMtu + " bytes (" + (negotiatedMtu - 3) + " usable).");
        } else {
            listener.onLog("MTU request failed with status " + statusCode + ".");
        }
        if (queue.inFlight("mtu", null)) {
            complete(ok, ok ? "MTU " + negotiatedMtu : "MTU request failed (" + statusCode + ")");
        }
        listener.onStateChanged();
    }

    /** From onServicesDiscovered. */
    public void servicesDiscovered(int statusCode) {
        boolean ok = statusCode == GATT_SUCCESS;
        status = ok ? "Connected · GATT services discovered" : "Service discovery failed · " + statusCode;
        listener.onLog(status);
        if (queue.inFlight("discover", null)) {
            complete(ok, ok ? "services discovered" : "discovery failed (" + statusCode + ")");
        }
        listener.onStateChanged();
    }

    /** From onCharacteristicRead; completes the read only when the UUID matches. */
    public void characteristicRead(String characteristicUuid, int statusCode) {
        boolean ok = statusCode == GATT_SUCCESS;
        UUID id = uuidOf(characteristicUuid);
        if (id != null && queue.completeIf("read", id, ok, ok ? "value received" : "read failed (" + statusCode + ")")) {
            return;
        }
        listener.onLog("Ignored unmatched read result for " + shortUuid(characteristicUuid) + ".");
    }

    /** From onCharacteristicWrite; a confirmed write releases the next chunk of a split payload. */
    public void characteristicWrite(String characteristicUuid, int statusCode) {
        boolean ok = statusCode == GATT_SUCCESS;
        UUID id = uuidOf(characteristicUuid);
        if (id != null && queue.completeIf("write", id, ok, ok ? "value written" : "write failed (" + statusCode + ")")) {
            if (ok) {
                continueChunks(characteristicUuid);
            } else {
                chunkedWrites.remove(characteristicUuid);
            }
            return;
        }
        listener.onLog("Ignored unmatched write result for " + shortUuid(characteristicUuid) + ".");
    }

    /** Queues a descriptor read. Returns false when there is no connection or a UUID is unusable. */
    public boolean readDescriptor(String characteristicUuid, final String descriptorUuid) {
        UUID id = requireUuid(characteristicUuid);
        String label = "read descriptor " + GattNames.descriptorLabel(descriptorUuid)
                + " of " + shortUuid(characteristicUuid);
        if (id == null || !ensureConnected(label)) {
            return false;
        }
        enqueue("descriptor:" + descriptorUuid, characteristicUuid, label, new Runnable() {
            @Override
            public void run() {
                if (!transport.readDescriptor(characteristicUuid, descriptorUuid)) {
                    complete(false, "descriptor read request rejected");
                }
            }
        });
        return true;
    }

    /** From onDescriptorRead; only the read of that descriptor on that characteristic completes. */
    public void descriptorRead(String characteristicUuid, String descriptorUuid, int statusCode) {
        boolean ok = statusCode == GATT_SUCCESS;
        UUID id = uuidOf(characteristicUuid);
        if (id != null && queue.completeIf("descriptor:" + descriptorUuid, id, ok,
                ok ? "value received" : "descriptor read failed (" + statusCode + ")")) {
            return;
        }
        listener.onLog("Ignored unmatched descriptor read result for "
                + GattNames.descriptorLabel(descriptorUuid) + " of " + shortUuid(characteristicUuid) + ".");
    }

    /** From onDescriptorWrite; the CCCD belongs to the characteristic it subscribes to. */
    public void descriptorWrite(String ownerCharacteristicUuid, int statusCode) {
        boolean ok = statusCode == GATT_SUCCESS;
        UUID id = uuidOf(ownerCharacteristicUuid);
        if (id != null) {
            boolean matched = queue.completeIf("subscribe", id, ok,
                    ok ? "descriptor written" : "descriptor write failed (" + statusCode + ")");
            matched = matched || queue.completeIf("unsubscribe", id, ok,
                    ok ? "descriptor cleared" : "descriptor clear failed (" + statusCode + ")");
            if (matched) {
                applyConfiguration(ownerCharacteristicUuid, ok);
                return;
            }
        }
        listener.onLog("Ignored unmatched descriptor result for " + shortUuid(ownerCharacteristicUuid) + ".");
    }

    /** True when the connected link accepted a high-priority request. */
    public boolean isHighPriorityRequested() {
        return highPriorityRequested;
    }

    /** True when the stack accepted a 2M PHY preference; older Android versions cannot. */
    public boolean isTwoMPhyRequested() {
        return twoMPhyRequested;
    }

    /** True while an automatic reconnect is scheduled, or a retried attempt is in flight. */
    public boolean isRetrying() {
        return retryPending || (attemptTimeout != null && attemptIsRetry);
    }

    /** Stops automatic reconnection, for example when the user selects another device. */
    public void stopRetrying(String reason) {
        chunkedWrites.clear();
        boolean attemptInFlight = attemptTimeout != null;
        userDisconnected = true;
        retryPending = false;
        attemptIsRetry = false;
        connected = false;
        mtu = DEFAULT_MTU;
        cancel(attemptTimeout);
        attemptTimeout = null;
        cancel(reconnectDelay);
        reconnectDelay = null;
        status = "Disconnected";
        listener.onLog("automatic reconnect stopped: " + reason + ".");
        if (attemptInFlight) {
            // The attempt may still succeed; abandon the link so its callback is ignored.
            attemptAbandoned = true;
            listener.onConnectTimedOut();
        }
        listener.onStateChanged();
    }

    /** From onCharacteristicChanged; copies the value and forwards it with its notify/indicate kind. */
    public void notification(String characteristicUuid, byte[] value) {
        if (value == null) {
            return;
        }
        listener.onNotification(characteristicUuid, value.clone(), isIndication(characteristicUuid));
    }

    public boolean isSubscribed(String characteristicUuid) {
        return subscriptions.containsKey(characteristicUuid);
    }

    /** The CCCD subscriptions currently held, so a rebuilt screen can re-arm them after reconnecting. */
    public Map<String, Boolean> subscriptions() {
        return new LinkedHashMap<>(subscriptions);
    }

    public boolean isIndication(String characteristicUuid) {
        Boolean indication = subscriptions.get(characteristicUuid);
        return indication != null && indication;
    }

    /** Queues a read. Returns false when there is no connection or the UUID is unusable. */
    public boolean readCharacteristic(String characteristicUuid) {
        final UUID id = requireUuid(characteristicUuid);
        if (id == null || !ensureConnected("read " + shortUuid(characteristicUuid))) {
            return false;
        }
        enqueue("read", characteristicUuid, "read " + shortUuid(characteristicUuid), new Runnable() {
            @Override
            public void run() {
                if (!transport.readCharacteristic(characteristicUuid)) {
                    complete(false, "read request rejected");
                }
            }
        });
        return true;
    }

    /**
     * Queues a write. A payload larger than the negotiated MTU is split into chunks, and each chunk
     * is only queued once the previous one is confirmed, so a failure part-way stops the rest.
     */
    public boolean writeCharacteristic(String characteristicUuid, final byte[] value, final boolean withoutResponse) {
        final UUID id = requireUuid(characteristicUuid);
        if (id == null || !ensureConnected("write " + shortUuid(characteristicUuid))) {
            return false;
        }
        if (chunkedWrites.containsKey(characteristicUuid)) {
            listener.onMessage("A segmented write to this characteristic is still in progress.");
            listener.onLog("write " + shortUuid(characteristicUuid)
                    + " skipped: the previous segmented write has not finished.");
            return false;
        }
        List<byte[]> chunks = split(value, payloadLimit());
        if (chunks.size() == 1) {
            queueWrite(characteristicUuid, chunks.get(0), withoutResponse, 1, 1);
            return true;
        }
        chunkedWrites.put(characteristicUuid, new ChunkedWrite(chunks, withoutResponse));
        listener.onLog("write " + shortUuid(characteristicUuid) + " split into " + chunks.size()
                + " chunks of at most " + payloadLimit() + " bytes at MTU " + mtu + ".");
        queueWrite(characteristicUuid, chunks.get(0), withoutResponse, 1, chunks.size());
        return true;
    }

    private void queueWrite(final String characteristicUuid, final byte[] chunk, final boolean withoutResponse,
                            final int index, final int total) {
        String label = total == 1
                ? "write " + shortUuid(characteristicUuid)
                : "write " + shortUuid(characteristicUuid) + " chunk " + index + "/" + total;
        enqueue("write", characteristicUuid, label, new Runnable() {
            @Override
            public void run() {
                if (!transport.writeCharacteristic(characteristicUuid, chunk.clone(), withoutResponse)) {
                    chunkedWrites.remove(characteristicUuid);
                    complete(false, "write rejected");
                }
            }
        });
    }

    /** Queues the next chunk after a confirmed write, or forgets the payload after a failure. */
    private void continueChunks(String characteristicUuid) {
        ChunkedWrite pending = chunkedWrites.get(characteristicUuid);
        if (pending == null) {
            return;
        }
        if (pending.sent + 1 >= pending.chunks.size()) {
            chunkedWrites.remove(characteristicUuid);
            listener.onLog("write " + shortUuid(characteristicUuid) + " sent in " + pending.chunks.size() + " chunks.");
            return;
        }
        pending.sent++;
        queueWrite(characteristicUuid, pending.chunks.get(pending.sent), pending.withoutResponse,
                pending.sent + 1, pending.chunks.size());
    }

    /** Cuts a payload into pieces of at most {@code limit} bytes; an empty value is one write. */
    static List<byte[]> split(byte[] value, int limit) {
        List<byte[]> chunks = new ArrayList<>();
        if (value.length == 0) {
            chunks.add(new byte[0]);
            return chunks;
        }
        for (int offset = 0; offset < value.length; offset += limit) {
            int end = Math.min(value.length, offset + limit);
            byte[] chunk = new byte[end - offset];
            System.arraycopy(value, offset, chunk, 0, chunk.length);
            chunks.add(chunk);
        }
        return chunks;
    }

    /** Registers for notify or indicate and writes the matching CCCD value. */
    public boolean subscribe(String characteristicUuid, final boolean indication) {
        final UUID id = requireUuid(characteristicUuid);
        if (id == null || !ensureConnected("subscribe " + shortUuid(characteristicUuid))) {
            return false;
        }
        pendingConfiguration.put(characteristicUuid, indication);
        enqueue("subscribe", characteristicUuid, "subscribe " + shortUuid(characteristicUuid), new Runnable() {
            @Override
            public void run() {
                if (!transport.setNotificationsEnabled(characteristicUuid, true)) {
                    pendingConfiguration.remove(characteristicUuid);
                    complete(false, "notification registration rejected");
                    return;
                }
                byte[] configuration = (indication ? ENABLE_INDICATION : ENABLE_NOTIFICATION).clone();
                if (!transport.writeClientConfiguration(characteristicUuid, configuration)) {
                    pendingConfiguration.remove(characteristicUuid);
                    complete(false, "no standard CCCD descriptor");
                    return;
                }
                listener.onLog("Notification subscription requested for " + shortUuid(characteristicUuid));
            }
        });
        return true;
    }

    /** Clears the CCCD and forgets the subscription once the peripheral confirms it. */
    public boolean unsubscribe(String characteristicUuid) {
        final UUID id = requireUuid(characteristicUuid);
        if (id == null || !ensureConnected("unsubscribe " + shortUuid(characteristicUuid))) {
            return false;
        }
        pendingConfiguration.put(characteristicUuid, null);
        enqueue("unsubscribe", characteristicUuid, "unsubscribe " + shortUuid(characteristicUuid), new Runnable() {
            @Override
            public void run() {
                if (!transport.setNotificationsEnabled(characteristicUuid, false)) {
                    pendingConfiguration.remove(characteristicUuid);
                    complete(false, "notification de-registration rejected");
                    return;
                }
                if (!transport.writeClientConfiguration(characteristicUuid, DISABLE_NOTIFICATION.clone())) {
                    pendingConfiguration.remove(characteristicUuid);
                    complete(false, "no standard CCCD descriptor");
                    return;
                }
                listener.onLog("Unsubscribe requested for " + shortUuid(characteristicUuid));
            }
        });
        return true;
    }

    /** Ends the session on purpose: no retries, pending work fails, nothing queued starts. */
    public void disconnect(String reason) {
        chunkedWrites.clear();
        userDisconnected = true;
        retryPending = false;
        attemptIsRetry = false;
        forgetSubscriptions();
        connected = false;
        mtu = DEFAULT_MTU;
        cancel(attemptTimeout);
        attemptTimeout = null;
        cancel(reconnectDelay);
        reconnectDelay = null;
        status = "Disconnected";
        queue.abort(reason);
        listener.onStateChanged();
    }

    /** Drops all work and pending timers without reporting, for teardown. */
    public void clear() {
        chunkedWrites.clear();
        cancel(attemptTimeout);
        attemptTimeout = null;
        cancel(reconnectDelay);
        reconnectDelay = null;
        queue.clear();
    }

    /** Schedules the connection timeout, then asks the host to open the link. */
    private void startAttempt(boolean asRetry) {
        attemptAbandoned = false;
        attemptIsRetry = asRetry;
        retryPending = false;
        cancel(attemptTimeout);
        cancel(reconnectDelay);
        reconnectDelay = null;
        attemptTimeout = new Runnable() {
            @Override
            public void run() {
                attemptTimedOut();
            }
        };
        scheduler.schedule(attemptTimeout, connectTimeoutMs);
        listener.onConnectRequested();
    }

    private void attemptTimedOut() {
        attemptTimeout = null;
        attemptAbandoned = true;
        listener.onLog("connection attempt timed out after " + (connectTimeoutMs / 1000) + "s.");
        listener.onConnectTimedOut();
        attemptFailed("timed out");
    }

    private void attemptFailed(String detail) {
        connected = false;
        mtu = DEFAULT_MTU;
        cancel(attemptTimeout);
        attemptTimeout = null;
        listener.onLog("connection attempt failed: " + detail + ".");
        retry(detail);
        listener.onStateChanged();
    }

    /** Waits, then tries once more, until {@link #MAX_RECONNECT_ATTEMPTS} is used up. */
    private void retry(String cause) {
        if (userDisconnected) {
            status = "Disconnected";
            return;
        }
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            status = "Disconnected · reconnect failed";
            listener.onLog("reconnect failed after " + reconnectAttempts + " attempt(s): " + cause + ".");
            return;
        }
        reconnectAttempts++;
        retryPending = true;
        status = "Reconnecting… (" + reconnectAttempts + "/" + MAX_RECONNECT_ATTEMPTS + ")";
        listener.onLog("reconnect " + reconnectAttempts + "/" + MAX_RECONNECT_ATTEMPTS + " in "
                + (RECONNECT_DELAY_MS / 1000) + "s: " + cause + ".");
        reconnectDelay = new Runnable() {
            @Override
            public void run() {
                startAttempt(true);
            }
        };
        scheduler.schedule(reconnectDelay, RECONNECT_DELAY_MS);
    }

    /** A payload being sent in MTU-sized pieces. */
    private static final class ChunkedWrite {
        final List<byte[]> chunks;
        final boolean withoutResponse;
        int sent;

        ChunkedWrite(List<byte[]> chunks, boolean withoutResponse) {
            this.chunks = chunks;
            this.withoutResponse = withoutResponse;
        }
    }

    /** Records or forgets a subscription once its CCCD write has been reported. */
    private void applyConfiguration(String characteristicUuid, boolean ok) {
        if (!pendingConfiguration.containsKey(characteristicUuid)) {
            return;
        }
        Boolean indication = pendingConfiguration.remove(characteristicUuid);
        if (!ok) {
            return;
        }
        if (indication == null) {
            subscriptions.remove(characteristicUuid);
        } else {
            subscriptions.put(characteristicUuid, indication);
        }
    }

    private void forgetSubscriptions() {
        subscriptions.clear();
        pendingConfiguration.clear();
    }

    private boolean ensureConnected(String label) {
        if (connected) {
            return true;
        }
        listener.onMessage("Connect to a BLE device first.");
        listener.onLog(label + " skipped: no connection.");
        return false;
    }

    private void enqueue(String kind, String characteristicUuid, String label, Runnable start) {
        queue.enqueue(new GattOperationQueue.Task(kind, uuidOf(characteristicUuid), label, start));
    }

    private void complete(boolean ok, String detail) {
        queue.complete(ok, detail);
    }

    private void cancel(Runnable task) {
        if (task != null) {
            scheduler.cancel(task);
        }
    }

    private UUID requireUuid(String characteristicUuid) {
        UUID id = uuidOf(characteristicUuid);
        if (id == null) {
            listener.onMessage("Invalid characteristic UUID.");
            listener.onLog("Operation skipped: " + characteristicUuid + " is not a valid UUID.");
        }
        return id;
    }

    private static UUID uuidOf(String value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * A well-known characteristic's name, or the same short form the rest of the app shows, for log
     * lines: a well-known UUID by its name, ff00 rather than 0000ff00 for an unassigned one, and
     * 6b1d0002 for a vendor UUID.
     */
    private static String shortUuid(String uuid) {
        return GattNames.characteristicLabel(uuid);
    }
}
