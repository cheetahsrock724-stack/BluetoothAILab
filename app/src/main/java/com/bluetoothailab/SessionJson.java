package com.bluetoothailab;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the session JSON export: app metadata, the observed devices and the activity log.
 *
 * <p>Written by hand and free of Android types (no org.json) so the exact bytes can be unit tested
 * on the JVM. Output is pretty-printed with two-space indentation and ends with a newline.
 */
public final class SessionJson {

    /** One device entry. {@code rssi} is null when the device never reported a signal strength. */
    public static final class Device {
        public final String source;
        public final String name;
        public final String address;
        public final Integer rssi;
        public final List<String> advertisedServices;
        public final String lastSeenIso;

        public Device(String source, String name, String address, Integer rssi,
                      List<String> advertisedServices, String lastSeenIso) {
            this.source = source;
            this.name = name;
            this.address = address;
            this.rssi = rssi;
            this.advertisedServices = advertisedServices;
            this.lastSeenIso = lastSeenIso;
        }
    }

    /** One notification or indication value, kept in arrival order. */
    public static final class Notification {
        public final String timeIso;
        public final String characteristicUuid;
        public final String type;
        public final String valueHex;
        public final int length;

        public Notification(String timeIso, String characteristicUuid, String type, String valueHex, int length) {
            this.timeIso = timeIso;
            this.characteristicUuid = characteristicUuid;
            this.type = type;
            this.valueHex = valueHex;
            this.length = length;
        }
    }

    private SessionJson() {
    }

    public static String build(String packageName, String version, String exportedAt,
                               List<Device> devices, List<Notification> notifications,
                               NotificationStats stats, List<String> logEntries) {
        StringBuilder out = new StringBuilder();
        out.append("{\n");
        out.append("  \"app\": \"Bluetooth AI Lab\",\n");
        out.append("  \"package\": ").append(quote(packageName)).append(",\n");
        out.append("  \"version\": ").append(quote(version)).append(",\n");
        out.append("  \"exportedAt\": ").append(quote(exportedAt)).append(",\n");
        out.append("  \"deviceCount\": ").append(devices.size()).append(",\n");
        out.append("  \"notificationCount\": ").append(notifications.size()).append(",\n");
        out.append("  \"notificationStats\": {")
                .append("\"count\": ").append(stats.count())
                .append(", \"spanMillis\": ").append(stats.spanMillis())
                .append(", \"valuesPerSecond\": ").append(String.format(Locale.US, "%.2f", stats.valuesPerSecond()))
                .append(", \"minIntervalMillis\": ").append(stats.minIntervalMillis())
                .append(", \"medianIntervalMillis\": ").append(String.format(Locale.US, "%.2f", stats.medianIntervalMillis()))
                .append(", \"maxIntervalMillis\": ").append(stats.maxIntervalMillis())
                .append(", \"byCharacteristic\": [");
        boolean firstCharacteristic = true;
        for (Map.Entry<String, Integer> entry : stats.byCharacteristic().entrySet()) {
            if (!firstCharacteristic) {
                out.append(", ");
            }
            firstCharacteristic = false;
            out.append("{\"characteristic\": ").append(quote(entry.getKey()))
                    .append(", \"count\": ").append(entry.getValue()).append('}');
        }
        out.append("]},\n");
        out.append("  \"devices\": [");
        for (int i = 0; i < devices.size(); i++) {
            Device d = devices.get(i);
            out.append(i == 0 ? "\n    " : ",\n    ");
            out.append("{\"source\": ").append(quote(d.source))
                    .append(", \"name\": ").append(quote(d.name))
                    .append(", \"address\": ").append(quote(d.address))
                    .append(", \"rssiDbm\": ").append(d.rssi == null ? "null" : String.valueOf(d.rssi))
                    .append(", \"advertisedServices\": [");
            for (int j = 0; j < d.advertisedServices.size(); j++) {
                if (j > 0) {
                    out.append(", ");
                }
                out.append(quote(d.advertisedServices.get(j)));
            }
            out.append("], \"lastSeen\": ").append(quote(d.lastSeenIso)).append('}');
        }
        out.append(devices.isEmpty() ? "],\n" : "\n  ],\n");
        out.append("  \"activityLog\": [");
        for (int i = 0; i < logEntries.size(); i++) {
            String[] parts = SessionExport.splitLog(logEntries.get(i));
            out.append(i == 0 ? "\n    " : ",\n    ");
            out.append("{\"time\": ").append(quote(parts[0]))
                    .append(", \"message\": ").append(quote(parts[1])).append('}');
        }
        out.append(logEntries.isEmpty() ? "],\n" : "\n  ],\n");
        out.append("  \"notifications\": [");
        for (int i = 0; i < notifications.size(); i++) {
            Notification n = notifications.get(i);
            out.append(i == 0 ? "\n    " : ",\n    ");
            out.append("{\"time\": ").append(quote(n.timeIso))
                    .append(", \"characteristic\": ").append(quote(n.characteristicUuid))
                    .append(", \"type\": ").append(quote(n.type))
                    .append(", \"valueHex\": ").append(quote(n.valueHex))
                    .append(", \"length\": ").append(n.length).append('}');
        }
        out.append(notifications.isEmpty() ? "]\n" : "\n  ]\n");
        out.append("}\n");
        return out.toString();
    }

    /** Quotes a JSON string; null becomes the empty string and control characters are escaped. */
    static String quote(String value) {
        if (value == null) {
            return "\"\"";
        }
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"') {
                out.append('\\').append('"');
            } else if (c == '\\') {
                out.append('\\').append('\\');
            } else if (c == '\n') {
                out.append('\\').append('n');
            } else if (c == '\r') {
                out.append('\\').append('r');
            } else if (c == '\t') {
                out.append('\\').append('t');
            } else if (c < 0x20) {
                out.append('\\').append('u').append(String.format(Locale.US, "%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        return out.append('"').toString();
    }
}
