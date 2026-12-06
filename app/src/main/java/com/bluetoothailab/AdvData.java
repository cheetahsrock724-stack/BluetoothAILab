package com.bluetoothailab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses a BLE advertising payload: the AD structures a scanner receives, not the scan result.
 *
 * <p>Handles the fields a lab actually reads - flags, Tx power, 16/32/128-bit service UUIDs,
 * service data, and manufacturer data with its company identifier - and stops at the first
 * structure that runs past the end of the buffer, so a truncated advertisement cannot make the
 * parser invent fields. Company names come from the SIG's company identifier list with corporate
 * suffixes trimmed for display; an unknown identifier is shown as its number.
 *
 * <p>Plain Java so the layout rules are unit tested without a radio.
 */
public final class AdvData {

    public static final class Manufacturer {
        public final int companyId;
        public final byte[] data;

        Manufacturer(int companyId, byte[] data) {
            this.companyId = companyId;
            this.data = data;
        }
    }

    public static final class ServiceData {
        public final String uuid;
        public final byte[] data;

        ServiceData(String uuid, byte[] data) {
            this.uuid = uuid;
            this.data = data;
        }
    }

    public static final class Payload {
        public final List<Integer> flags = new ArrayList<>();
        public final List<String> services = new ArrayList<>();
        public final List<ServiceData> serviceData = new ArrayList<>();
        public final List<Manufacturer> manufacturers = new ArrayList<>();
        public final List<Integer> txPower = new ArrayList<>();

        public boolean isEmpty() {
            return flags.isEmpty() && services.isEmpty() && serviceData.isEmpty()
                    && manufacturers.isEmpty() && txPower.isEmpty();
        }

        /** The parsed fields as display lines; empty when the advertisement carried none of them. */
        public List<String> describe() {
            List<String> lines = new ArrayList<>();
            if (!flags.isEmpty()) {
                int bits = flags.get(0);
                lines.add("flags: 0x" + String.format(Locale.US, "%02x", bits)
                        + " (" + flagText(bits) + ")");
            }
            if (!txPower.isEmpty()) {
                lines.add("Tx power: " + txPower.get(0) + " dBm");
            }
            if (!services.isEmpty()) {
                lines.add("services: " + join(services, ", "));
            }
            for (Manufacturer manufacturer : manufacturers) {
                String name = companyName(manufacturer.companyId);
                lines.add("manufacturer 0x" + String.format(Locale.US, "%04x", manufacturer.companyId)
                        + (name == null ? "" : " (" + name + ")")
                        + ": " + hexCapped(manufacturer.data));
            }
            for (ServiceData entry : serviceData) {
                lines.add("service data " + entry.uuid + ": " + hexCapped(entry.data));
            }
            return lines;
        }
    }

    private static final int MAX_DISPLAYED_BYTES = 12;
    private static final Map<Integer, String> COMPANIES = new HashMap<>();

    static {
        COMPANIES.put(0x0002, "Intel");
        COMPANIES.put(0x0006, "Microsoft");
        COMPANIES.put(0x000D, "Texas Instruments");
        COMPANIES.put(0x000F, "Broadcom");
        COMPANIES.put(0x001D, "Qualcomm");
        COMPANIES.put(0x004C, "Apple");
        COMPANIES.put(0x0059, "Nordic Semiconductor");
        COMPANIES.put(0x0075, "Samsung Electronics");
        COMPANIES.put(0x0087, "Garmin International");
        COMPANIES.put(0x009E, "Bose");
        COMPANIES.put(0x009F, "Suunto");
        COMPANIES.put(0x00CC, "Beats Electronics");
        COMPANIES.put(0x00D1, "Polar Electro");
        COMPANIES.put(0x00E0, "Google");
        COMPANIES.put(0x012D, "Sony");
        COMPANIES.put(0x0171, "Amazon.com");
        COMPANIES.put(0x01DA, "Logitech International");
        COMPANIES.put(0x02E5, "Espressif Systems");
        COMPANIES.put(0x02F2, "GoPro");
        COMPANIES.put(0x0304, "Oura Health");
        COMPANIES.put(0x038F, "Xiaomi");
        COMPANIES.put(0x05A7, "Sonos");
        COMPANIES.put(0x067C, "Tile");
        COMPANIES.put(0x0CC2, "Anker Innovations");
    }

    private AdvData() {
    }

    /** The company name for a SIG identifier, or null when this table does not carry it. */
    public static String companyName(int companyId) {
        return COMPANIES.get(companyId);
    }

    public static Payload parse(byte[] raw) {
        Payload payload = new Payload();
        if (raw == null) {
            return payload;
        }
        int index = 0;
        while (index < raw.length) {
            int length = raw[index] & 0xff;
            if (length == 0) {
                break;
            }
            int typeIndex = index + 1;
            int end = index + length;
            if (length < 1 || typeIndex >= raw.length || end >= raw.length) {
                break; // a structure running past the buffer is a truncated advertisement
            }
            int type = raw[typeIndex] & 0xff;
            int start = index + 2;
            int dataLength = length - 1;
            switch (type) {
                case 0x01:
                    if (dataLength >= 1) {
                        payload.flags.add(raw[start] & 0xff);
                    }
                    break;
                case 0x0A:
                    if (dataLength >= 1) {
                        payload.txPower.add((int) (byte) raw[start]);
                    }
                    break;
                case 0x02:
                case 0x03:
                    addServices(payload.services, raw, start, dataLength, 2);
                    break;
                case 0x04:
                case 0x05:
                    addServices(payload.services, raw, start, dataLength, 4);
                    break;
                case 0x06:
                case 0x07:
                    addServices(payload.services, raw, start, dataLength, 16);
                    break;
                case 0x16:
                    if (dataLength >= 2) {
                        payload.serviceData.add(new ServiceData(
                                hex16(u16(raw, start)), slice(raw, start + 2, dataLength - 2)));
                    }
                    break;
                case 0x20:
                    if (dataLength >= 4) {
                        payload.serviceData.add(new ServiceData(
                                hex32(u32(raw, start)), slice(raw, start + 4, dataLength - 4)));
                    }
                    break;
                case 0x21:
                    if (dataLength >= 16) {
                        payload.serviceData.add(new ServiceData(
                                uuid128(raw, start), slice(raw, start + 16, dataLength - 16)));
                    }
                    break;
                case 0xFF:
                    if (dataLength >= 2) {
                        payload.manufacturers.add(new Manufacturer(
                                u16(raw, start), slice(raw, start + 2, dataLength - 2)));
                    }
                    break;
                default:
                    break; // local name and anything else is not part of this parsed view
            }
            index = end + 1;
        }
        return payload;
    }

    private static void addServices(List<String> into, byte[] raw, int start, int dataLength, int width) {
        for (int offset = 0; offset + width <= dataLength; offset += width) {
            if (width == 2) {
                into.add(hex16(u16(raw, start + offset)));
            } else if (width == 4) {
                into.add(hex32(u32(raw, start + offset)));
            } else {
                into.add(uuid128(raw, start + offset));
            }
        }
    }

    private static String flagText(int bits) {
        List<String> parts = new ArrayList<>();
        if ((bits & 0x01) != 0) {
            parts.add("LE Limited Discoverable");
        }
        if ((bits & 0x02) != 0) {
            parts.add("LE General Discoverable");
        }
        if ((bits & 0x04) != 0) {
            parts.add("BR/EDR not supported");
        }
        if ((bits & 0x08) != 0) {
            parts.add("Simultaneous LE and BR/EDR (Controller)");
        }
        if ((bits & 0x10) != 0) {
            parts.add("Simultaneous LE and BR/EDR (Host)");
        }
        return parts.isEmpty() ? "no bits set" : join(parts, " · ");
    }

    private static String hexCapped(byte[] value) {
        if (value.length == 0) {
            return "(no data)";
        }
        StringBuilder out = new StringBuilder();
        int shown = Math.min(value.length, MAX_DISPLAYED_BYTES);
        for (int i = 0; i < shown; i++) {
            out.append(i == 0 ? "" : " ").append(String.format(Locale.US, "%02X", value[i]));
        }
        if (value.length > MAX_DISPLAYED_BYTES) {
            out.append(" … (").append(value.length).append(" B)");
        }
        return out.toString();
    }

    private static byte[] slice(byte[] raw, int start, int length) {
        byte[] copy = new byte[Math.max(length, 0)];
        System.arraycopy(raw, start, copy, 0, copy.length);
        return copy;
    }

    private static int u16(byte[] raw, int offset) {
        return (raw[offset] & 0xff) | ((raw[offset + 1] & 0xff) << 8);
    }

    private static long u32(byte[] raw, int offset) {
        return (raw[offset] & 0xffL) | ((raw[offset + 1] & 0xffL) << 8)
                | ((raw[offset + 2] & 0xffL) << 16) | ((raw[offset + 3] & 0xffL) << 24);
    }

    private static String hex16(int value) {
        return String.format(Locale.US, "%04x", value);
    }

    private static String hex32(long value) {
        return String.format(Locale.US, "%08x", value);
    }

    /** A 128-bit UUID arrives least significant byte first. */
    private static String uuid128(byte[] raw, int offset) {
        StringBuilder reversed = new StringBuilder();
        for (int i = 15; i >= 0; i--) {
            reversed.append(String.format(Locale.US, "%02x", raw[offset + i]));
        }
        String hex = reversed.toString();
        return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-" + hex.substring(12, 16)
                + "-" + hex.substring(16, 20) + "-" + hex.substring(20, 32);
    }

    private static String join(List<String> parts, String separator) {
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (out.length() > 0) {
                out.append(separator);
            }
            out.append(part);
        }
        return out.toString();
    }
}
