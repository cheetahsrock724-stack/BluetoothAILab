package com.bluetoothailab;

import static org.junit.Assert.assertEquals;

import java.util.TimeZone;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class NotificationTextTest {

    private static final String CHAR_A = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";

    private TimeZone originalZone;

    @Before
    public void useUtcSoTheClockIsPredictable() {
        originalZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @After
    public void restoreTimeZone() {
        TimeZone.setDefault(originalZone);
    }

    private static NotificationLog.Entry entry(long at, byte[] value, boolean indication) {
        NotificationLog log = new NotificationLog();
        log.add(at, CHAR_A, value, indication);
        return log.latest();
    }

    @Test
    public void headingShowsClockKindAndShortUuid() {
        assertEquals("00:00:00 · notify · 6b1d0002", NotificationText.heading(entry(0L, new byte[] {1}, false)));
        assertEquals("01:01:01 · indicate · 6b1d0002",
                NotificationText.heading(entry(3_661_000L, new byte[] {1}, true)));
    }

    @Test
    public void aStringCharacteristicShowsItsTextOnce() {
        NotificationLog log = new NotificationLog();
        log.add(0L, "00002a00-0000-1000-8000-00805f9b34fb", "LED ON".getBytes(), false);

        assertEquals("\"LED ON\"\n4C 45 44 20 4F 4E\n00002a00-0000-1000-8000-00805f9b34fb",
                NotificationText.details(log.latest()));
    }

    @Test
    public void detailsLeadWithTheDecodedReadingForAStandardCharacteristic() {
        NotificationLog log = new NotificationLog();
        log.add(0L, "00002a19-0000-1000-8000-00805f9b34fb", new byte[] {87}, false);

        assertEquals("87 %\n57\n\"W\"\n00002a19-0000-1000-8000-00805f9b34fb",
                NotificationText.details(log.latest()));
    }

    @Test
    public void headingUsesTheStandardNameWhenThereIsOne() {
        NotificationLog log = new NotificationLog();
        log.add(0L, "00002a19-0000-1000-8000-00805f9b34fb", new byte[] {87}, false);

        assertEquals("00:00:00 · notify · Battery Level", NotificationText.heading(log.latest()));
        assertEquals("Battery Level", NotificationText.label("00002a19-0000-1000-8000-00805f9b34fb"));
        assertEquals("6b1d0002", NotificationText.label(CHAR_A));
    }

    @Test
    public void headingPadsSingleDigitFields() {
        assertEquals("09:05:07 · notify · 6b1d0002",
                NotificationText.heading(entry((9 * 3600 + 5 * 60 + 7) * 1000L, new byte[] {1}, false)));
    }

    @Test
    public void detailsShowHexAndThePrintableText() {
        assertEquals("4C 45 44 20 4F 4E\n\"LED ON\"\n" + CHAR_A,
                NotificationText.details(entry(0L, "LED ON".getBytes(), false)));
    }

    @Test
    public void detailsShowOnlyHexWhenTheValueDoesNotPrint() {
        assertEquals("12 34\n" + CHAR_A,
                NotificationText.details(entry(0L, new byte[] {0x12, 0x34}, true)));
    }

    @Test
    public void detailsKeepTheFullUuidEvenWhenTheValueIsLong() {
        byte[] value = new byte[20];
        for (int i = 0; i < value.length; i++) {
            value[i] = 0x12;
        }

        StringBuilder expected = new StringBuilder();
        for (int i = 0; i < value.length; i++) {
            expected.append(i == 0 ? "12" : " 12");
        }

        assertEquals(expected + "\n" + CHAR_A, NotificationText.details(entry(0L, value, false)));
    }

    @Test
    public void cardIsTheHeadingThenTheDetails() {
        NotificationLog.Entry entry = entry(0L, new byte[] {0x4F, 0x4E}, false);

        assertEquals(NotificationText.heading(entry) + "\n" + NotificationText.details(entry),
                NotificationText.card(entry));
        assertEquals("00:00:00 · notify · 6b1d0002\n4F 4E\n\"ON\"\n" + CHAR_A,
                NotificationText.card(entry));
    }

    @Test
    public void shortUuidKeepsEightCharacters() {
        assertEquals("6b1d0002", NotificationText.shortUuid(CHAR_A));
        assertEquals("short", NotificationText.shortUuid("short"));
        assertEquals("", NotificationText.shortUuid(null));
    }
}
