package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class NotificationStreamTest {

    /** Small holder so the tests can build a list of entries without the Activity. */
    private static final class Entries {
        final List<NotificationLog.Entry> list = new ArrayList<>();

        Entries add(String uuid, long at, byte... value) {
            list.add(new NotificationLog.Entry(at, uuid, value, false));
            return this;
        }
    }

    @Test public void oneTwoAndFourByteValuesAreUnsignedLittleEndian() {
        assertEquals(255.0, NotificationStream.numeric(new byte[]{(byte) 0xff}), 0.001);
        assertEquals(300.0, NotificationStream.numeric(new byte[]{0x2c, 0x01}), 0.001);
        assertEquals(65535.0, NotificationStream.numeric(new byte[]{(byte) 0xff, (byte) 0xff}), 0.001);
        assertEquals(1.0, NotificationStream.numeric(new byte[]{1, 0, 0, 0}), 0.001);
        assertNull(NotificationStream.numeric(new byte[]{1, 2, 3}));
        assertNull(NotificationStream.numeric(null));
    }

    @Test public void pointsOnlyIncludeOneCharacteristicAndSkipNonNumericValues() {
        Entries data = new Entries()
                .add("A", 1, (byte) 10)
                .add("B", 2, (byte) 99)
                .add("A", 3, new byte[]{1, 2, 3})
                .add("A", 4, new byte[]{20, 0});
        List<NotificationStream.Point> points = NotificationStream.points(data.list, "A");
        assertEquals(2, points.size());
        assertEquals(10.0, points.get(0).value, 0.001);
        assertEquals(20.0, points.get(1).value, 0.001);
        assertTrue(NotificationStream.points(data.list, "missing").isEmpty());
    }

    @Test public void summaryReportsCountRangeAndLatest() {
        Entries data = new Entries().add("A", 1, (byte) 5).add("A", 2, (byte) 9);
        String summary = NotificationStream.summary(data.list, "A");
        assertTrue(summary.contains("2 numeric values"));
        assertTrue(summary.contains("min 5"));
        assertTrue(summary.contains("max 9"));
        assertTrue(summary.contains("latest 9"));
        assertTrue(NotificationStream.summary(new ArrayList<>(), "A").contains("No numeric values"));
    }

    @Test public void streamCsvHasOneRowPerNotificationAndANumericColumn() {
        Entries data = new Entries().add("A", 1, (byte) 100).add("A", 2, new byte[]{1, 2, 3});
        String csv = NotificationStream.csv(data.list, "Buds", "AA:BB");
        String[] lines = csv.split("\n");
        assertEquals(3, lines.length);
        assertEquals("time,device,address,type,characteristic,length,value_hex,numeric", lines[0]);
        assertTrue(lines[1].endsWith(",64,100"));
        assertTrue(lines[1].contains("Buds"));
        assertTrue(lines[2].endsWith(","));
        assertFalse(csv.contains("\r"));
    }
}
