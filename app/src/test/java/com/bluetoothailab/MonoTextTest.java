package com.bluetoothailab;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MonoTextTest {

    @Test
    public void aMacAddressIsOneToken() {
        assertArrayEquals(new int[] {0, 17}, MonoText.ranges("A4:CF:12:34:56:78"));
        assertArrayEquals(new int[] {9, 26}, MonoText.ranges("Address: A4:CF:12:34:56:78"));
    }

    @Test
    public void aFullUuidIsOneToken() {
        String uuid = "00002a19-0000-1000-8000-00805f9b34fb";

        assertArrayEquals(new int[] {0, uuid.length()}, MonoText.ranges(uuid));
    }

    @Test
    public void aHexByteRunAndAn0xNumberAreTokens() {
        assertArrayEquals(new int[] {0, 11}, MonoText.ranges("4C 45 44 20"));
        assertArrayEquals(new int[] {13, 19}, MonoText.ranges("manufacturer 0x02e5"));
    }

    @Test
    public void aNotificationRowCarriesExactlyTheTokensItShouldStyle() {
        NotificationLog.Entry entry = new NotificationLog.Entry(0L,
                "00002902-0000-1000-8000-00805f9b34fb", new byte[] {0x02, 0x00}, false);

        assertArrayEquals(new int[] {0, 5, 6, 42}, MonoText.ranges(NotificationText.details(entry)));
    }

    @Test
    public void anActivityLogLineStylesItsAddressAndKeepsTheProse() {
        String line = "10:42:07  BLE observed: Buds · A4:CF:12:34:56:78";

        assertArrayEquals(new int[] {31, 48}, MonoText.ranges(line));
    }

    @Test
    public void proseAndSingleNumbersStayInTheBodyFace() {
        assertEquals(0, MonoText.ranges("Bond: BONDED · Descriptors: 3").length);
        assertEquals(0, MonoText.ranges("Firmware 1.2.0").length);
        assertEquals(0, MonoText.ranges("").length);
        assertEquals(0, MonoText.ranges(null).length);
    }
}
