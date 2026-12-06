package com.bluetoothailab;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The text a notification row shows: clock time, notify/indicate kind and the characteristic's name
 * (or its shortened UUID) on the heading line, then the hex value, the printable form when the whole value prints, and the full
 * characteristic UUID.
 *
 * <p>Plain Java so the shape of the card is pinned by unit tests instead of by looking at the app.
 * The clock uses the device's time zone, so tests fix the default before formatting.
 */
public final class NotificationText {

    private NotificationText() {
    }

    /** "12:34:56 · notify · Battery Level" — the heading of a history row and of the live card. */
    public static String heading(NotificationLog.Entry entry) {
        return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(entry.at))
                + " · " + entry.type() + " · " + label(entry.characteristicUuid);
    }

    /**
     * The reading for a standard characteristic when one can be decoded, then the hex bytes, the
     * quoted text form when every byte prints, and the full UUID. Hex is always kept: a notification
     * is evidence, not only a number.
     */
    public static String details(NotificationLog.Entry entry) {
        String reading = GattValues.decode(entry.characteristicUuid, entry.value);
        String text = NotificationLog.text(entry.value);
        String quoted = text == null ? null : "\"" + text + "\"";
        // A string characteristic's reading is already its text, so printing the quoted form again
        // would show the same words twice.
        boolean repeatText = quoted != null && !quoted.equals(reading);
        return (reading == null ? "" : reading + "\n")
                + NotificationLog.hex(entry.value)
                + (repeatText ? "\n" + quoted : "")
                + "\n" + entry.characteristicUuid;
    }

    /** What the live card shows: heading, newline, details. */
    public static String card(NotificationLog.Entry entry) {
        return heading(entry) + "\n" + details(entry);
    }

    /** The standard name when the UUID has one, otherwise its short form. */
    public static String label(String uuid) {
        String name = GattNames.characteristicName(uuid);
        return name != null ? name : shortUuid(uuid);
    }

    /** The first eight characters of a UUID, or the whole thing when it is shorter than that. */
    public static String shortUuid(String uuid) {
        if (uuid == null) {
            return "";
        }
        return uuid.length() <= 8 ? uuid : uuid.substring(0, 8);
    }
}
