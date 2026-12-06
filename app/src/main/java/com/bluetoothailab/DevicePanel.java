package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the characteristics a connected device reports into the controls of a generated panel.
 *
 * <p>The "generation" is local and rule-based, not a trained model: each characteristic becomes a
 * row with the operations its property bits allow, so the panel is exactly the device's own surface
 * and nothing is invented. Plain Java so the decoding and the labels are unit tested; the property
 * numbers mirror {@code android.bluetooth.BluetoothGattCharacteristic}, which this class does not
 * import.
 */
public final class DevicePanel {

    public static final int PROPERTY_READ = 0x02;
    public static final int PROPERTY_WRITE_NO_RESPONSE = 0x04;
    public static final int PROPERTY_WRITE = 0x08;
    public static final int PROPERTY_NOTIFY = 0x10;
    public static final int PROPERTY_INDICATE = 0x20;

    /** One characteristic, reduced to what the panel can offer for it. */
    public static final class Control {
        public final String characteristicUuid;
        public final int properties;

        Control(String characteristicUuid, int properties) {
            this.characteristicUuid = characteristicUuid;
            this.properties = properties;
        }

        public boolean canRead() {
            return (properties & PROPERTY_READ) != 0;
        }

        public boolean canWrite() {
            return (properties & (PROPERTY_WRITE | PROPERTY_WRITE_NO_RESPONSE)) != 0;
        }

        public boolean canSubscribe() {
            return (properties & (PROPERTY_NOTIFY | PROPERTY_INDICATE)) != 0;
        }

        public boolean actionable() {
            return canRead() || canWrite() || canSubscribe();
        }

        /** The short hex form, as the app labels every characteristic. */
        public String label() {
            return GattNames.shortForm(characteristicUuid);
        }

        /** True when this is a well-known SIG characteristic the panel can name. */
        public boolean standard() {
            return GattNames.characteristicName(characteristicUuid) != null;
        }

        /** The standard name when there is one, otherwise the short hex label. */
        public String title() {
            String name = GattNames.characteristicName(characteristicUuid);
            return name != null ? name : label();
        }

        /** The operations offered, in a fixed order so the panel reads the same every time. */
        public String subtitle() {
            List<String> parts = new ArrayList<>();
            if (canRead()) {
                parts.add("READ");
            }
            if (canWrite()) {
                parts.add("WRITE");
            }
            if (canSubscribe()) {
                parts.add((properties & PROPERTY_INDICATE) != 0 && (properties & PROPERTY_NOTIFY) == 0
                        ? "INDICATE" : "NOTIFY");
            }
            if (parts.isEmpty()) {
                return "no standard operations";
            }
            StringBuilder out = new StringBuilder();
            for (String part : parts) {
                if (out.length() > 0) {
                    out.append(" · ");
                }
                out.append(part);
            }
            return out.toString();
        }
    }

    private DevicePanel() {
    }

    public static Control control(String characteristicUuid, int properties) {
        return new Control(characteristicUuid, properties);
    }

    /** The notification button's label for a row, so a rebuild cannot leave it stale. */
    public static String toggleLabel(Control control, boolean subscribed) {
        return (subscribed ? "DISABLE" : "ENABLE") + " NOTIFICATIONS " + control.title();
    }

    /** Keeps only the rows that offer something, preserving the device's own order. */
    public static List<Control> actionable(List<Control> controls) {
        List<Control> kept = new ArrayList<>();
        if (controls == null) {
            return kept;
        }
        for (Control control : controls) {
            if (control != null && control.actionable()) {
                kept.add(control);
            }
        }
        return kept;
    }
}
