package com.bluetoothailab;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Builds the flattened session CSV: a single header, one row per observed device, notification and
 * activity-log entry, all with the same eleven columns so one parser reads the whole file.
 *
 * <p>Plain Java (no Android types) so the format and its quoting can be unit tested on the JVM.
 */
public final class SessionExport {

    public static final String CSV_HEADER = "record_type,source,name,address,rssi_dbm,advertised_services,"
            + "last_seen,time,message,characteristic_uuid,value_hex";

    /** The device columns of a CSV row. The timestamp is pre-formatted and carries its own offset. */
    public static final class Device {
        public final String source;
        public final String name;
        public final String address;
        public final String services;
        public final String lastSeenIso;
        public final int rssi;

        public Device(String source, String name, String address, int rssi, String services, String lastSeenIso) {
            this.source = source;
            this.name = name;
            this.address = address;
            this.rssi = rssi;
            this.services = services;
            this.lastSeenIso = lastSeenIso;
        }
    }

    /** One notification or indication, attributed to the connected device it came from. */
    public static final class Notification {
        public final String type;
        public final String name;
        public final String address;
        public final String time;
        public final String characteristicUuid;
        public final String valueHex;

        public Notification(String type, String name, String address, String time,
                            String characteristicUuid, String valueHex) {
            this.type = type;
            this.name = name;
            this.address = address;
            this.time = time;
            this.characteristicUuid = characteristicUuid;
            this.valueHex = valueHex;
        }
    }

    private SessionExport() {
    }

    /** Devices, then notifications, then log entries, every row carrying all eleven columns. */
    public static String csv(List<Device> devices, List<Notification> notifications, List<String> logEntries) {
        StringBuilder out = new StringBuilder(CSV_HEADER).append('\n');
        for (Device d : devices) {
            out.append("device").append(',')
                    .append(csvCell(d.source)).append(',')
                    .append(csvCell(d.name)).append(',')
                    .append(csvCell(d.address)).append(',')
                    .append(d.rssi == 0 ? "" : String.valueOf(d.rssi)).append(',')
                    .append(csvCell(d.services)).append(',')
                    .append(csvCell(d.lastSeenIso)).append(",,,,\n");
        }
        for (Notification n : notifications) {
            out.append("notification").append(',')
                    .append(csvCell(n.type)).append(',')
                    .append(csvCell(n.name)).append(',')
                    .append(csvCell(n.address)).append(",,,,")
                    .append(csvCell(n.time)).append(',')
                    .append(csvCell("")).append(',')
                    .append(csvCell(n.characteristicUuid)).append(',')
                    .append(csvCell(n.valueHex)).append('\n');
        }
        for (String entry : logEntries) {
            String[] parts = splitLog(entry);
            out.append("log");
            for (int i = 0; i < 7; i++) {
                out.append(','); // six empty device columns, then the separator before the time
            }
            out.append(csvCell(parts[0])).append(',').append(csvCell(parts[1])).append(",,\n");
        }
        return out.toString();
    }

    /**
     * A leading one of these makes Excel, Sheets and LibreOffice run the cell as a formula. Device
     * names, advertised strings and log messages come from whoever is broadcasting nearby, so an
     * export opened on a desktop must not be able to execute what a peripheral put in its name.
     */
    private static final String FORMULA_STARTERS = "=+-@\t\r";

    /** Neutralises formula starters, then quotes a field containing a comma, quote or line break. */
    public static String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String cell = !value.isEmpty() && FORMULA_STARTERS.indexOf(value.charAt(0)) >= 0
                ? "'" + value
                : value;
        if (cell.indexOf(',') >= 0 || cell.indexOf('"') >= 0 || cell.indexOf('\n') >= 0 || cell.indexOf('\r') >= 0) {
            StringBuilder quoted = new StringBuilder().append('"');
            for (int i = 0; i < cell.length(); i++) {
                char c = cell.charAt(i);
                quoted.append(c);
                if (c == '"') {
                    quoted.append('"');
                }
            }
            return quoted.append('"').toString();
        }
        return cell;
    }

    /** Splits a "HH:mm:ss  message" log entry; an entry without the separator is all message. */
    public static String[] splitLog(String entry) {
        int split = entry.indexOf("  ");
        return split < 0 ? new String[]{"", entry} : new String[]{entry.substring(0, split), entry.substring(split + 2)};
    }

    /**
     * ISO-8601 timestamp in the device's time zone with the UTC offset in effect at that instant,
     * for example {@code 2026-12-06T09:30:00+01:00}, or {@code ...Z} for UTC. Without the offset a
     * session could not be placed in time once the file left the phone that recorded it.
     */
    public static String iso(long time) {
        String local = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(new Date(time));
        int offsetMinutes = TimeZone.getDefault().getOffset(time) / 60000;
        if (offsetMinutes == 0) {
            return local + "Z";
        }
        int minutes = Math.abs(offsetMinutes);
        return local + (offsetMinutes < 0 ? "-" : "+")
                + String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
    }
}
