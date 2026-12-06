package com.bluetoothailab;

import java.util.ArrayList;
import java.util.List;

/**
 * What a HACK DEVICE run collected, as one summary instead of a log line per value.
 *
 * <p>Plain Java so the layout and the failure accounting are unit tested. Values are kept in read
 * order; a failed read is recorded without a value so the summary can say so rather than quietly
 * leaving a characteristic out.
 */
public final class HackReport {

    /** One characteristic the run tried to read. */
    public static final class Row {
        public final String characteristicUuid;
        public final String valueHex;
        public final int length;

        Row(String characteristicUuid, String valueHex, int length) {
            this.characteristicUuid = characteristicUuid;
            this.valueHex = valueHex;
            this.length = length;
        }

        public boolean ok() {
            return valueHex != null;
        }
    }

    private final List<Row> rows = new ArrayList<>();

    /** Records one read; a null value means the read failed. */
    public void add(String characteristicUuid, byte[] value) {
        rows.add(new Row(characteristicUuid, value == null ? null : NotificationLog.hex(value),
                value == null ? 0 : value.length));
    }

    public void clear() {
        rows.clear();
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    public int size() {
        return rows.size();
    }

    public int failures() {
        int failed = 0;
        for (Row row : rows) {
            if (!row.ok()) {
                failed++;
            }
        }
        return failed;
    }

    public List<Row> rows() {
        return new ArrayList<>(rows);
    }

    /** A header, then one line per characteristic: the short UUID and its value in bytes. */
    public String summary() {
        if (rows.isEmpty()) {
            return "HACK RESULTS · nothing was read.";
        }
        StringBuilder out = new StringBuilder("HACK RESULTS · ")
                .append(size() - failures()).append(" value(s)");
        if (failures() > 0) {
            out.append(" · ").append(failures()).append(" failed");
        }
        for (Row row : rows) {
            out.append('\n').append(shorten(row.characteristicUuid)).append(" · ")
                    .append(row.ok() ? row.valueHex + " (" + row.length + " B)" : "read failed");
        }
        return out.toString();
    }

    /** The first eight hex digits, like the buttons in the Inspector use. */
    static String shorten(String uuid) {
        if (uuid == null) {
            return "?";
        }
        return uuid.length() > 8 ? uuid.substring(0, 8) : uuid;
    }
}
