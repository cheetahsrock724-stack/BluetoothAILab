package com.bluetoothailab;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The device fingerprint: the standard identity characteristics read on request and shown as one
 * card.
 *
 * <p>Deliberately a list of targets rather than an automatic routine - eight reads on connect is a
 * visible cost on a slow peripheral, and a lab tool should not spend the link before the user asks.
 * Only characteristics that are present and readable are targeted, in a fixed order, and each value
 * goes through {@link GattValues} so the card shows "87 %" or a quoted name rather than raw bytes.
 * Plain Java, unit tested without Android.
 */
public final class DeviceInfo {

    /** Identity characteristics in the order the card reads, all standard and all decodable. */
    private static final String[] SHORT_TARGETS = {"2a00", "2a29", "2a24", "2a25", "2a26", "2a27", "2a28", "2a19"};

    private DeviceInfo() {
    }

    /** The full SIG UUIDs of the identity characteristics, in reading order. */
    public static List<String> targets() {
        List<String> uuids = new ArrayList<>();
        for (String shortUuid : SHORT_TARGETS) {
            uuids.add(shortUuid + "-0000-1000-8000-00805f9b34fb");
        }
        return uuids;
    }

    /** The targets the device actually exposes as readable, keeping the card's order. */
    public static List<String> readableTargets(List<String> readableCharacteristicUuids) {
        List<String> readable = new ArrayList<>();
        if (readableCharacteristicUuids == null) {
            return readable;
        }
        for (String target : targets()) {
            for (String available : readableCharacteristicUuids) {
                if (target.equalsIgnoreCase(available)) {
                    readable.add(target);
                    break;
                }
            }
        }
        return readable;
    }

    /**
     * One card body: the device identity, then one line per field that was read. A failed read says
     * so instead of disappearing, and an unreadable value keeps its hex.
     */
    public static String card(String name, String address, Map<String, byte[]> values) {
        StringBuilder out = new StringBuilder();
        out.append(name).append(" · ").append(address);
        if (values == null || values.isEmpty()) {
            return out.append("\nNo standard identity characteristics were readable.").toString();
        }
        Map<String, byte[]> ordered = new LinkedHashMap<>();
        for (String target : targets()) {
            for (Map.Entry<String, byte[]> entry : values.entrySet()) {
                if (target.equalsIgnoreCase(entry.getKey())) {
                    ordered.put(target, entry.getValue());
                }
            }
        }
        for (Map.Entry<String, byte[]> entry : ordered.entrySet()) {
            byte[] value = entry.getValue();
            String reading = value == null ? "read failed" : GattValues.decode(entry.getKey(), value);
            if (reading == null) {
                reading = value == null ? "read failed" : NotificationLog.hex(value) + " (" + value.length + " B)";
            }
            out.append('\n').append(GattNames.characteristicLabel(entry.getKey())).append(": ").append(reading);
        }
        return out.toString();
    }
}
