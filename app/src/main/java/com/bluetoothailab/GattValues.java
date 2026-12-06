package com.bluetoothailab;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Turns the bytes of a well-known standard characteristic into a reading with its unit, e.g.
 * "87 %" for Battery Level or "72 bpm" for Heart Rate Measurement.
 *
 * <p>Plain Java and deliberately conservative: a decoder returns null whenever the UUID is not one
 * it knows, the value is too short, or the layout says something impossible (a month of 13, a
 * battery above 100 %, a control character where a name should be). Callers then show the hex, so
 * an unknown or malformed value is never dressed up as a reading. Field layouts follow the SIG
 * characteristic specifications; the flag-controlled layouts (heart rate value width and RR
 * intervals, weight units) are handled in both variants.
 */
public final class GattValues {

    private GattValues() {
    }

    /** The decoded reading, or null when this value has no reading this class can vouch for. */
    public static String decode(String characteristicUuid, byte[] value) {
        if (value == null) {
            return null;
        }
        String id = GattNames.shortForm(characteristicUuid);
        if ("2a19".equals(id)) {
            return batteryLevel(value);
        }
        if ("2a37".equals(id)) {
            return heartRate(value);
        }
        if ("2a6e".equals(id) || "2a1f".equals(id)) {
            return temperature(value, "°C");
        }
        if ("2a20".equals(id)) {
            return temperature(value, "°F");
        }
        if ("2a6f".equals(id)) {
            return humidity(value);
        }
        if ("2a6d".equals(id)) {
            return pressure(value);
        }
        if ("2a08".equals(id)) {
            return dateTime(value, 7);
        }
        if ("2a2b".equals(id)) {
            return currentTime(value);
        }
        if ("2a07".equals(id)) {
            return value.length < 1 ? null : (byte) value[0] + " dBm";
        }
        if ("2a06".equals(id)) {
            return alertLevel(value);
        }
        if ("2a38".equals(id)) {
            return bodyLocation(value);
        }
        if ("2a9d".equals(id)) {
            return weight(value);
        }
        if ("2a00".equals(id) || "2a24".equals(id) || "2a25".equals(id) || "2a26".equals(id)
                || "2a27".equals(id) || "2a28".equals(id) || "2a29".equals(id)) {
            return text(value);
        }
        return null;
    }

    private static String batteryLevel(byte[] value) {
        if (value.length < 1) {
            return null;
        }
        int percent = value[0] & 0xff;
        return percent > 100 ? null : percent + " %";
    }

    /**
     * Flags bit 0 selects a uint8 or uint16 rate; bit 4 adds RR intervals in 1/1024 s. Other optional
     * fields are skipped because they do not change where the rate sits.
     */
    private static String heartRate(byte[] value) {
        if (value.length < 1) {
            return null;
        }
        int flags = value[0] & 0xff;
        boolean wide = (flags & 0x01) != 0;
        int offset = 1;
        int rate;
        if (wide) {
            if (value.length < offset + 2) {
                return null;
            }
            rate = u16(value, offset);
            offset += 2;
        } else {
            if (value.length < offset + 1) {
                return null;
            }
            rate = value[offset] & 0xff;
            offset++;
        }
        if (rate == 0) {
            return null;
        }
        String reading = rate + " bpm";
        if ((flags & 0x10) != 0) {
            if ((flags & 0x08) != 0) {
                offset += 2; // energy expended, kJ
            }
            if (value.length >= offset + 2) {
                int rr = u16(value, offset);
                if (rr > 0) {
                    reading += " · RR " + Math.round(rr * 1000.0 / 1024.0) + " ms";
                }
            }
        }
        return reading;
    }

    private static String temperature(byte[] value, String unit) {
        if (value.length < 2) {
            return null;
        }
        return String.format(Locale.US, "%.2f %s", s16(value, 0) / 100.0, unit);
    }

    private static String humidity(byte[] value) {
        if (value.length < 2) {
            return null;
        }
        int raw = u16(value, 0);
        return raw > 10000 ? null : String.format(Locale.US, "%.2f %%RH", raw / 100.0);
    }

    private static String pressure(byte[] value) {
        if (value.length < 4) {
            return null;
        }
        long raw = u32(value, 0);
        return String.format(Locale.US, "%.2f hPa", raw / 1000.0);
    }

    private static String dateTime(byte[] value, int needed) {
        if (value.length < needed) {
            return null;
        }
        int year = u16(value, 0);
        int month = value[2] & 0xff;
        int day = value[3] & 0xff;
        int hour = value[4] & 0xff;
        int minute = value[5] & 0xff;
        int second = value[6] & 0xff;
        if (year < 1582 || month < 1 || month > 12 || day < 1 || day > 31
                || hour > 23 || minute > 59 || second > 59) {
            return null;
        }
        return String.format(Locale.US, "%04d-%02d-%02d %02d:%02d:%02d", year, month, day, hour, minute, second);
    }

    /** Current Time carries the same seven leading fields as Date Time plus a day-of-week byte. */
    private static String currentTime(byte[] value) {
        return value.length < 10 ? null : dateTime(value, 7);
    }

    private static String alertLevel(byte[] value) {
        if (value.length < 1) {
            return null;
        }
        switch (value[0]) {
            case 0:
                return "No alert";
            case 1:
                return "Mild alert";
            case 2:
                return "High alert";
            default:
                return null;
        }
    }

    private static String bodyLocation(byte[] value) {
        if (value.length < 1) {
            return null;
        }
        String[] places = {"Other", "Chest", "Wrist", "Finger", "Hand", "Ear", "Foot"};
        int location = value[0] & 0xff;
        return location < places.length ? places[location] : null;
    }

    /** Flags bit 0 selects imperial units; SI is 0.005 kg, imperial 0.01 lb. */
    private static String weight(byte[] value) {
        if (value.length < 3) {
            return null;
        }
        boolean imperial = (value[0] & 0x01) != 0;
        int raw = u16(value, 1);
        if (imperial) {
            return String.format(Locale.US, "%.2f lb", raw * 0.01);
        }
        return String.format(Locale.US, "%.3f kg", raw * 0.005);
    }

    /** A UTF-8 string characteristic, only when every byte is printable text. */
    private static String text(byte[] value) {
        if (value.length == 0) {
            return null;
        }
        String decoded;
        try {
            decoded = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(value))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
        for (int i = 0; i < decoded.length(); i++) {
            if (Character.isISOControl(decoded.charAt(i))) {
                return null;
            }
        }
        return "\"" + decoded + "\"";
    }

    private static int u16(byte[] value, int offset) {
        return (value[offset] & 0xff) | ((value[offset + 1] & 0xff) << 8);
    }

    private static int s16(byte[] value, int offset) {
        return (short) u16(value, offset);
    }

    private static long u32(byte[] value, int offset) {
        return (value[offset] & 0xffL) | ((value[offset + 1] & 0xffL) << 8)
                | ((value[offset + 2] & 0xffL) << 16) | ((value[offset + 3] & 0xffL) << 24);
    }
}
