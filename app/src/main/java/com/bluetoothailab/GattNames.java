package com.bluetoothailab;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Names for the well-known Bluetooth SIG UUIDs, so a panel can say "Battery Level" rather than
 * 2a19.
 *
 * <p>Only the curated entries below are named. Anything else returns null and keeps its hex: a
 * vendor UUID that a custom profile invented must not be labelled with a guess, or the panel would
 * claim the device exposes something its own interface never said. Plain Java so this is tested
 * without Android; the base UUID is the SIG's 16/32-bit expansion.
 */
public final class GattNames {

    private static final String BASE = "-0000-1000-8000-00805f9b34fb";
    private static final Map<String, String> CHARACTERISTICS = new HashMap<>();
    private static final Map<String, String> SERVICES = new HashMap<>();
    private static final Map<String, String> DESCRIPTORS = new HashMap<>();

    static {
        CHARACTERISTICS.put("2a00", "Device Name");
        CHARACTERISTICS.put("2a01", "Appearance");
        CHARACTERISTICS.put("2a04", "Preferred Connection Parameters");
        CHARACTERISTICS.put("2a05", "Service Changed");
        CHARACTERISTICS.put("2a06", "Alert Level");
        CHARACTERISTICS.put("2a07", "Tx Power Level");
        CHARACTERISTICS.put("2a08", "Date Time");
        CHARACTERISTICS.put("2a18", "Glucose Measurement");
        CHARACTERISTICS.put("2a19", "Battery Level");
        CHARACTERISTICS.put("2a1c", "Temperature Measurement");
        CHARACTERISTICS.put("2a1e", "Intermediate Temperature");
        CHARACTERISTICS.put("2a1f", "Temperature Celsius");
        CHARACTERISTICS.put("2a20", "Temperature Fahrenheit");
        CHARACTERISTICS.put("2a21", "Measurement Interval");
        CHARACTERISTICS.put("2a23", "System ID");
        CHARACTERISTICS.put("2a24", "Model Number");
        CHARACTERISTICS.put("2a25", "Serial Number");
        CHARACTERISTICS.put("2a26", "Firmware Revision");
        CHARACTERISTICS.put("2a27", "Hardware Revision");
        CHARACTERISTICS.put("2a28", "Software Revision");
        CHARACTERISTICS.put("2a29", "Manufacturer Name");
        CHARACTERISTICS.put("2a2a", "Regulatory Certification Data");
        CHARACTERISTICS.put("2a2b", "Current Time");
        CHARACTERISTICS.put("2a31", "Scan Refresh");
        CHARACTERISTICS.put("2a35", "Blood Pressure Measurement");
        CHARACTERISTICS.put("2a37", "Heart Rate Measurement");
        CHARACTERISTICS.put("2a38", "Body Sensor Location");
        CHARACTERISTICS.put("2a39", "Heart Rate Control Point");
        CHARACTERISTICS.put("2a49", "Blood Pressure Feature");
        CHARACTERISTICS.put("2a4a", "HID Information");
        CHARACTERISTICS.put("2a4b", "Report Map");
        CHARACTERISTICS.put("2a4c", "HID Control Point");
        CHARACTERISTICS.put("2a4d", "Report");
        CHARACTERISTICS.put("2a4e", "Protocol Mode");
        CHARACTERISTICS.put("2a50", "PnP ID");
        CHARACTERISTICS.put("2a51", "Glucose Feature");
        CHARACTERISTICS.put("2a52", "Record Access Control Point");
        CHARACTERISTICS.put("2a5b", "Cycling Speed and Cadence Measurement");
        CHARACTERISTICS.put("2a5c", "Cycling Speed and Cadence Feature");
        CHARACTERISTICS.put("2a5d", "Sensor Location");
        CHARACTERISTICS.put("2a63", "Cycling Power Measurement");
        CHARACTERISTICS.put("2a67", "Cycling Power Control Point");
        CHARACTERISTICS.put("2a6e", "Temperature");
        CHARACTERISTICS.put("2a6f", "Humidity");
        CHARACTERISTICS.put("2a6d", "Pressure");
        CHARACTERISTICS.put("2a9d", "Weight Measurement");
        CHARACTERISTICS.put("2a9e", "Weight Scale Feature");
        CHARACTERISTICS.put("2aa6", "Central Address Resolution");

        SERVICES.put("1800", "Generic Access");
        SERVICES.put("1801", "Generic Attribute");
        SERVICES.put("1802", "Immediate Alert");
        SERVICES.put("1803", "Link Loss");
        SERVICES.put("1804", "Tx Power");
        SERVICES.put("1805", "Current Time");
        SERVICES.put("1808", "Glucose");
        SERVICES.put("1809", "Health Thermometer");
        SERVICES.put("180a", "Device Information");
        SERVICES.put("180d", "Heart Rate");
        SERVICES.put("180f", "Battery");
        SERVICES.put("1810", "Blood Pressure");
        SERVICES.put("1811", "Alert Notification");
        SERVICES.put("1812", "Human Interface Device");
        SERVICES.put("1813", "Scan Parameters");
        SERVICES.put("1814", "Running Speed and Cadence");
        SERVICES.put("1815", "Automation IO");
        SERVICES.put("1816", "Cycling Speed and Cadence");
        SERVICES.put("1818", "Cycling Power");
        SERVICES.put("181a", "Environmental Sensing");
        SERVICES.put("181c", "User Data");
        SERVICES.put("181d", "Weight Scale");
        SERVICES.put("181f", "Continuous Glucose Monitoring");

        DESCRIPTORS.put("2900", "Extended Properties");
        DESCRIPTORS.put("2901", "Characteristic User Description");
        DESCRIPTORS.put("2902", "Client Characteristic Configuration");
        DESCRIPTORS.put("2903", "Server Characteristic Configuration");
        DESCRIPTORS.put("2904", "Characteristic Presentation Format");
        DESCRIPTORS.put("2905", "Characteristic Aggregate Format");
        DESCRIPTORS.put("2908", "Report Reference");
    }

    private GattNames() {
    }

    /**
     * The 4- or 8-hex form of a SIG UUID, or the first eight characters of anything else.
     * Returns "?" for a null UUID.
     */
    public static String shortForm(String uuid) {
        String key = key(uuid);
        if (key != null) {
            return key;
        }
        if (uuid == null) {
            return "?";
        }
        return uuid.length() > 8 ? uuid.substring(0, 8) : uuid;
    }

    /** The standard characteristic name, or null when the UUID is not one of the curated ones. */
    public static String characteristicName(String uuid) {
        String key = key(uuid);
        return key == null ? null : CHARACTERISTICS.get(key);
    }

    /** The standard service name, or null when the UUID is not one of the curated ones. */
    public static String serviceName(String uuid) {
        String key = key(uuid);
        return key == null ? null : SERVICES.get(key);
    }

    /** A characteristic as the app labels it: its standard name, else its short form. */
    public static String characteristicLabel(String uuid) {
        String name = characteristicName(uuid);
        return name != null ? name : shortForm(uuid);
    }

    /** A descriptor as the app labels it: "Client Characteristic Configuration · 2902", else its UUID. */
    public static String descriptorLabel(String uuid) {
        String name = descriptorName(uuid);
        return name != null ? name + " · " + shortForm(uuid) : String.valueOf(uuid);
    }

    /** A service heading's text: "BATTERY SERVICE · 180f", else "SERVICE" and the UUID. */
    public static String serviceHeading(String uuid) {
        String name = serviceName(uuid);
        return name != null ? name.toUpperCase(java.util.Locale.ROOT) + " SERVICE · " + shortForm(uuid)
                : "SERVICE · " + shortForm(uuid);
    }

    /** The standard descriptor name, or null when the UUID is not one of the curated ones. */
    public static String descriptorName(String uuid) {
        String key = key(uuid);
        return key == null ? null : DESCRIPTORS.get(key);
    }

    private static String key(String uuid) {
        if (uuid == null) {
            return null;
        }
        String lower = uuid.trim().toLowerCase(Locale.ROOT);
        String shortHex;
        if (lower.endsWith(BASE)) {
            shortHex = lower.substring(0, lower.length() - BASE.length());
        } else {
            shortHex = lower;
        }
        if (shortHex.length() == 8 && shortHex.startsWith("0000")) {
            shortHex = shortHex.substring(4);
        }
        if ((shortHex.length() != 4 && shortHex.length() != 8) || !isHex(shortHex)) {
            return null;
        }
        return shortHex;
    }

    private static boolean isHex(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                return false;
            }
        }
        return true;
    }
}
