package com.bluetoothailab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Everything an in-progress session needs in order to be rebuilt after Android recreates the
 * Activity: the page, the selection, the activity log, the observed device rows, the notification
 * history and the CCCD subscriptions to re-arm once a link is up again.
 *
 * <p>Plain Java, encoded as a small line-based text so it can ride in a Bundle and be unit tested on
 * the JVM. The BLE link itself cannot be serialised, so the restored Activity asks the session for a
 * new one and re-arms the subscriptions listed here. Unknown, malformed or version-mismatched lines
 * are skipped instead of failing the restore, and every field is escaped so a device name or log
 * message containing tabs or newlines cannot corrupt the rest of the snapshot.
 */
public final class SessionSnapshot {

    public static final String VERSION = "v1";

    /** One observed device, without the Android object, which is looked up by address on restore. */
    public static final class Device {
        public final String source;
        public final String name;
        public final String address;
        public final int rssi;
        public final String services;
        public final long seen;

        public Device(String source, String name, String address, int rssi, String services, long seen) {
            this.source = source;
            this.name = name;
            this.address = address;
            this.rssi = rssi;
            this.services = services;
            this.seen = seen;
        }
    }

    /** A CCCD subscription worth re-establishing after the screen is rebuilt. */
    public static final class Subscription {
        public final String characteristicUuid;
        public final boolean indication;

        public Subscription(String characteristicUuid, boolean indication) {
            this.characteristicUuid = characteristicUuid;
            this.indication = indication;
        }
    }

    public final String page;
    public final String selectedAddress;
    public final String targetAddress;
    public final List<String> logEntries;
    public final List<Device> devices;
    public final List<NotificationLog.Entry> notifications;
    public final List<Subscription> subscriptions;

    public SessionSnapshot(String page, String selectedAddress, String targetAddress,
                           List<String> logEntries, List<Device> devices,
                           List<NotificationLog.Entry> notifications, List<Subscription> subscriptions) {
        this.page = page == null ? "" : page;
        this.selectedAddress = selectedAddress == null ? "" : selectedAddress;
        this.targetAddress = targetAddress == null ? "" : targetAddress;
        this.logEntries = copy(logEntries);
        this.devices = copy(devices);
        this.notifications = copy(notifications);
        this.subscriptions = copy(subscriptions);
    }

    public static SessionSnapshot empty() {
        return new SessionSnapshot("", "", "", Collections.<String>emptyList(),
                Collections.<Device>emptyList(), Collections.<NotificationLog.Entry>emptyList(),
                Collections.<Subscription>emptyList());
    }

    public boolean isEmpty() {
        return page.isEmpty() && selectedAddress.isEmpty() && targetAddress.isEmpty()
                && logEntries.isEmpty() && devices.isEmpty() && notifications.isEmpty()
                && subscriptions.isEmpty();
    }

    /** The current page and the subscriptions session still holds. */
    public static SessionSnapshot of(String page, String selectedAddress, String targetAddress,
                                     List<String> logEntries, List<Device> devices,
                                     List<NotificationLog.Entry> notifications,
                                     java.util.Map<String, Boolean> subscriptions) {
        List<Subscription> rows = new ArrayList<>();
        for (java.util.Map.Entry<String, Boolean> entry : subscriptions.entrySet()) {
            rows.add(new Subscription(entry.getKey(), Boolean.TRUE.equals(entry.getValue())));
        }
        return new SessionSnapshot(page, selectedAddress, targetAddress, logEntries, devices, notifications, rows);
    }

    public String encode() {
        StringBuilder out = new StringBuilder(VERSION).append('\n');
        out.append("page\t").append(escape(page)).append('\n');
        out.append("selected\t").append(escape(selectedAddress)).append('\n');
        out.append("target\t").append(escape(targetAddress)).append('\n');
        for (String entry : logEntries) {
            out.append("log\t").append(escape(entry)).append('\n');
        }
        for (Device d : devices) {
            out.append("device\t").append(escape(d.source)).append('\t').append(escape(d.name))
                    .append('\t').append(escape(d.address)).append('\t').append(d.rssi)
                    .append('\t').append(escape(d.services)).append('\t').append(d.seen).append('\n');
        }
        for (NotificationLog.Entry e : notifications) {
            out.append("note\t").append(e.at).append('\t').append(escape(e.characteristicUuid))
                    .append('\t').append(e.indication ? '1' : '0').append('\t')
                    .append(escape(NotificationLog.hex(e.value))).append('\n');
        }
        for (Subscription s : subscriptions) {
            out.append("sub\t").append(escape(s.characteristicUuid))
                    .append('\t').append(s.indication ? '1' : '0').append('\n');
        }
        return out.toString();
    }

    /** Reads back whatever it recognises; a null, empty or foreign snapshot yields {@link #empty()}. */
    public static SessionSnapshot decode(String text) {
        if (text == null || text.isEmpty()) {
            return empty();
        }
        String[] lines = text.split("\n", -1);
        if (lines.length == 0 || !VERSION.equals(lines[0])) {
            return empty();
        }
        String page = "";
        String selected = "";
        String target = "";
        List<String> logs = new ArrayList<>();
        List<Device> devices = new ArrayList<>();
        List<NotificationLog.Entry> notifications = new ArrayList<>();
        List<Subscription> subscriptions = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            try {
                if ("page".equals(parts[0]) && parts.length == 2) {
                    page = unescape(parts[1]);
                } else if ("selected".equals(parts[0]) && parts.length == 2) {
                    selected = unescape(parts[1]);
                } else if ("target".equals(parts[0]) && parts.length == 2) {
                    target = unescape(parts[1]);
                } else if ("log".equals(parts[0]) && parts.length == 2) {
                    logs.add(unescape(parts[1]));
                } else if ("device".equals(parts[0]) && parts.length == 7) {
                    devices.add(new Device(unescape(parts[1]), unescape(parts[2]), unescape(parts[3]),
                            Integer.parseInt(parts[4]), unescape(parts[5]), Long.parseLong(parts[6])));
                } else if ("note".equals(parts[0]) && parts.length == 5) {
                    notifications.add(new NotificationLog.Entry(Long.parseLong(parts[1]),
                            unescape(parts[2]), parseHex(unescape(parts[4])), "1".equals(parts[3])));
                } else if ("sub".equals(parts[0]) && parts.length == 3) {
                    subscriptions.add(new Subscription(unescape(parts[1]), "1".equals(parts[2])));
                }
            } catch (NumberFormatException ignored) {
                // A damaged line is dropped; the rest of the session is still worth restoring.
            }
        }
        return new SessionSnapshot(page, selected, target, logs, devices, notifications, subscriptions);
    }

    private static byte[] parseHex(String text) {
        String cleaned = text.trim();
        if (cleaned.isEmpty()) {
            return new byte[0];
        }
        String[] parts = cleaned.split(" ");
        byte[] value = new byte[parts.length];
        for (int i = 0; i < parts.length; i++) {
            value[i] = (byte) Integer.parseInt(parts[i], 16);
        }
        return value;
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\') {
                out.append("\\\\");
            } else if (c == '\t') {
                out.append("\\t");
            } else if (c == '\n') {
                out.append("\\n");
            } else if (c == '\r') {
                out.append("\\r");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String unescape(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                if (next == 't') {
                    out.append('\t');
                } else if (next == 'n') {
                    out.append('\n');
                } else if (next == 'r') {
                    out.append('\r');
                } else {
                    out.append(next);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static <T> List<T> copy(List<T> values) {
        return values == null ? new ArrayList<T>() : new ArrayList<>(values);
    }
}
