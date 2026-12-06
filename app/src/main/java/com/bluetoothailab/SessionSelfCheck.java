package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs the real {@link GattSession} against a scripted peripheral, without a radio.
 *
 * <p>This is the app's own end-to-end check of the layer between Android's BluetoothGatt and the
 * screens: connect, MTU, discovery, read, subscribe, notification, a split write and disconnect.
 * It fabricates no device and shows nothing as observed hardware - it proves the session engine
 * and its queue work, which is exactly what cannot be exercised in this build environment.
 */
public final class SessionSelfCheck {

    private static final String CHARACTERISTIC = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";

    /** One named assertion with its outcome and a short observed detail. */
    public static final class Step {
        public final String name;
        public final boolean passed;
        public final String detail;

        Step(String name, boolean passed, String detail) {
            this.name = name;
            this.passed = passed;
            this.detail = detail;
        }
    }

    private SessionSelfCheck() {
    }

    /** Runs the scenario once; every step is independent so one failure does not hide the rest. */
    public static List<Step> run() {
        List<Step> steps = new ArrayList<>();
        FakePeripheral peripheral = new FakePeripheral();
        Recorder recorder = new Recorder();
        IdleScheduler scheduler = new IdleScheduler();
        GattSession session = new GattSession(peripheral, 1000, 1000, scheduler, recorder);

        session.connect();
        steps.add(new Step("connection requested", recorder.connectRequested,
                recorder.connectRequested ? "host asked to open the link" : "no connect request"));
        session.connectionStateChanged(GattSession.GATT_SUCCESS, true);
        steps.add(new Step("connected", session.isConnected(), session.status()));

        steps.add(new Step("MTU requested", peripheral.mtuRequested,
                "requested " + peripheral.requestedMtu));
        session.mtuChanged(185, GattSession.GATT_SUCCESS);
        steps.add(new Step("MTU negotiated", session.mtu() == 185, session.mtu() + " bytes"));

        steps.add(new Step("services requested", peripheral.discoveryRequested, "discoverServices"));
        session.servicesDiscovered(GattSession.GATT_SUCCESS);
        steps.add(new Step("services discovered", session.status().contains("discovered"), session.status()));

        boolean readQueued = session.readCharacteristic(CHARACTERISTIC);
        session.characteristicRead(CHARACTERISTIC, GattSession.GATT_SUCCESS);
        steps.add(new Step("read completes", readQueued && peripheral.readRequested,
                readQueued ? "transport read requested" : "read was refused"));

        boolean subscribeQueued = session.subscribe(CHARACTERISTIC, false);
        session.descriptorWrite(CHARACTERISTIC, GattSession.GATT_SUCCESS);
        steps.add(new Step("subscription armed", subscribeQueued && session.isSubscribed(CHARACTERISTIC),
                subscribeQueued ? "CCCD written" : "subscribe was refused"));

        session.notification(CHARACTERISTIC, new byte[]{42});
        steps.add(new Step("notification delivered", recorder.notifications == 1,
                recorder.notifications + " value(s) received"));

        byte[] payload = new byte[300];
        for (int i = 0; i < payload.length; i++) {
            payload[i] = (byte) i;
        }
        boolean writeQueued = session.writeCharacteristic(CHARACTERISTIC, payload, false);
        session.characteristicWrite(CHARACTERISTIC, GattSession.GATT_SUCCESS);
        session.characteristicWrite(CHARACTERISTIC, GattSession.GATT_SUCCESS);
        byte[] sent = peripheral.joinedWrites();
        steps.add(new Step("split write reassembled", writeQueued && java.util.Arrays.equals(payload, sent),
                peripheral.writes.size() + " chunk(s), " + sent.length + " byte(s)"));

        session.disconnect("self-check finished");
        steps.add(new Step("disconnect", !session.isConnected() && "Disconnected".equals(session.status()),
                session.status()));
        return steps;
    }

    public static boolean allPassed(List<Step> steps) {
        if (steps == null || steps.isEmpty()) {
            return false;
        }
        for (Step step : steps) {
            if (!step.passed) {
                return false;
            }
        }
        return true;
    }

    /** A peripheral that accepts every request; results are delivered by the driver above. */
    private static final class FakePeripheral implements GattTransport {
        final List<byte[]> writes = new ArrayList<>();
        boolean mtuRequested;
        int requestedMtu;
        boolean discoveryRequested;
        boolean readRequested;

        @Override
        public boolean requestMtu(int mtu) {
            mtuRequested = true;
            requestedMtu = mtu;
            return true;
        }

        @Override
        public boolean discoverServices() {
            discoveryRequested = true;
            return true;
        }

        @Override
        public boolean readCharacteristic(String characteristicUuid) {
            readRequested = true;
            return true;
        }

        @Override
        public boolean readDescriptor(String characteristicUuid, String descriptorUuid) {
            return true;
        }

        @Override
        public boolean writeCharacteristic(String characteristicUuid, byte[] value, boolean withoutResponse) {
            writes.add(value.clone());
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

        byte[] joinedWrites() {
            int size = 0;
            for (byte[] write : writes) {
                size += write.length;
            }
            byte[] out = new byte[size];
            int offset = 0;
            for (byte[] write : writes) {
                System.arraycopy(write, 0, out, offset, write.length);
                offset += write.length;
            }
            return out;
        }
    }

    /** Never runs delayed work: this scenario completes each operation by hand. */
    private static final class IdleScheduler implements GattOperationQueue.Scheduler {
        @Override
        public void schedule(Runnable task, long delayMs) {
        }

        @Override
        public void cancel(Runnable task) {
        }
    }

    private static final class Recorder implements GattSession.Listener {
        boolean connectRequested;
        int notifications;

        @Override
        public void onLog(String message) {
        }

        @Override
        public void onStateChanged() {
        }

        @Override
        public void onMessage(String message) {
        }

        @Override
        public void onConnectRequested() {
            connectRequested = true;
        }

        @Override
        public void onConnectTimedOut() {
        }

        @Override
        public void onNotification(String characteristicUuid, byte[] value, boolean indication) {
            notifications++;
        }
    }
}
