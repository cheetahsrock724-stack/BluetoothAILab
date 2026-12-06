package com.bluetoothailab;

import java.util.UUID;

/**
 * GATT session state machine: connection state, negotiated MTU, and one-at-a-time operations.
 *
 * <p>Deliberately free of Android types. The app backs {@link GattTransport} with a live
 * BluetoothGatt and feeds the callback entry points below; tests use a fake transport and drive the
 * same code. Operations are serialized by {@link GattOperationQueue}, which also rejects callbacks
 * from a timed-out operation and must not start queued work on a closing connection.
 */
public final class GattSession {

    public static final int GATT_SUCCESS = 0;
    public static final int DEFAULT_MTU = 23;
    public static final int MAX_MTU = 517;

    static final byte[] ENABLE_NOTIFICATION = {0x01, 0x00};
    static final byte[] ENABLE_INDICATION = {0x02, 0x00};

    /** Receives log lines, UI refresh requests, and messages the user should see. */
    public interface Listener {
        void onLog(String message);

        void onStateChanged();

        void onMessage(String message);
    }

    private final GattTransport transport;
    private final GattOperationQueue queue;
    private final Listener listener;
    private boolean connected;
    private int mtu = DEFAULT_MTU;
    private String status = "Not connected";

    public GattSession(GattTransport transport, long timeoutMs, GattOperationQueue.Scheduler scheduler,
                       Listener listener) {
        this.transport = transport;
        this.listener = listener;
        this.queue = new GattOperationQueue(timeoutMs, scheduler, new GattOperationQueue.Listener() {
            @Override
            public void onLog(String message) {
                GattSession.this.listener.onLog(message);
            }

            @Override
            public void onFailed(String label, String detail) {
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

    /** Marks the user-initiated connection attempt, before the stack replies. */
    public void beginConnecting() {
        status = "Connecting…";
    }

    /** Marks a connection attempt the stack refused before any callback arrived. */
    public void connectionAttemptFailed() {
        connected = false;
        mtu = DEFAULT_MTU;
        status = "Connection failed";
        listener.onStateChanged();
    }

    /** From onConnectionStateChange: a non-zero status is an error, otherwise connectedNow is the state. */
    public void connectionStateChanged(int statusCode, boolean connectedNow) {
        if (statusCode != GATT_SUCCESS) {
            connected = false;
            mtu = DEFAULT_MTU;
            status = "GATT error " + statusCode;
            listener.onLog("connection error " + statusCode);
            queue.abort("connection error " + statusCode);
            listener.onStateChanged();
            return;
        }
        if (connectedNow) {
            connected = true;
            mtu = DEFAULT_MTU;
            status = "Connected · negotiating MTU";
            listener.onLog("connected; requesting MTU.");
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
            status = "Disconnected";
            listener.onLog("disconnected.");
            queue.abort("connection closed");
        }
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
        listener.onLog("Ignored unmatched read result for " + characteristicUuid + ".");
    }

    /** From onCharacteristicWrite. */
    public void characteristicWrite(String characteristicUuid, int statusCode) {
        boolean ok = statusCode == GATT_SUCCESS;
        UUID id = uuidOf(characteristicUuid);
        if (id != null && queue.completeIf("write", id, ok, ok ? "value written" : "write failed (" + statusCode + ")")) {
            return;
        }
        listener.onLog("Ignored unmatched write result for " + characteristicUuid + ".");
    }

    /** From onDescriptorWrite; the CCCD belongs to the characteristic it subscribes to. */
    public void descriptorWrite(String ownerCharacteristicUuid, int statusCode) {
        boolean ok = statusCode == GATT_SUCCESS;
        UUID id = uuidOf(ownerCharacteristicUuid);
        if (id != null && queue.completeIf("subscribe", id, ok, ok ? "descriptor written" : "descriptor write failed (" + statusCode + ")")) {
            return;
        }
        listener.onLog("Ignored unmatched descriptor result for " + ownerCharacteristicUuid + ".");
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

    /** Queues a write, refusing payloads that exceed the negotiated MTU. */
    public boolean writeCharacteristic(String characteristicUuid, final byte[] value, final boolean withoutResponse) {
        final UUID id = requireUuid(characteristicUuid);
        if (id == null || !ensureConnected("write " + shortUuid(characteristicUuid))) {
            return false;
        }
        if (value.length > payloadLimit()) {
            listener.onMessage("Too long for the current MTU: max " + payloadLimit() + " bytes.");
            listener.onLog("Write skipped: " + value.length + " bytes exceeds the " + payloadLimit()
                    + " byte payload limit at MTU " + mtu + ".");
            return false;
        }
        enqueue("write", characteristicUuid, "write " + shortUuid(characteristicUuid), new Runnable() {
            @Override
            public void run() {
                if (!transport.writeCharacteristic(characteristicUuid, value.clone(), withoutResponse)) {
                    complete(false, "write rejected");
                }
            }
        });
        return true;
    }

    /** Registers for notify or indicate and writes the matching CCCD value. */
    public boolean subscribe(String characteristicUuid, final boolean indication) {
        final UUID id = requireUuid(characteristicUuid);
        if (id == null || !ensureConnected("subscribe " + shortUuid(characteristicUuid))) {
            return false;
        }
        enqueue("subscribe", characteristicUuid, "subscribe " + shortUuid(characteristicUuid), new Runnable() {
            @Override
            public void run() {
                if (!transport.setNotificationsEnabled(characteristicUuid, true)) {
                    complete(false, "notification registration rejected");
                    return;
                }
                byte[] configuration = (indication ? ENABLE_INDICATION : ENABLE_NOTIFICATION).clone();
                if (!transport.writeClientConfiguration(characteristicUuid, configuration)) {
                    complete(false, "no standard CCCD descriptor");
                    return;
                }
                listener.onLog("Notification subscription requested for " + characteristicUuid);
            }
        });
        return true;
    }

    /** Ends the session locally: pending work fails and nothing queued starts. */
    public void disconnect(String reason) {
        connected = false;
        mtu = DEFAULT_MTU;
        status = "Disconnected";
        queue.abort(reason);
    }

    /** Drops all work without reporting, for teardown. */
    public void clear() {
        queue.clear();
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

    private static String shortUuid(String uuid) {
        return uuid == null || uuid.length() <= 8 ? String.valueOf(uuid) : uuid.substring(0, 8);
    }
}
