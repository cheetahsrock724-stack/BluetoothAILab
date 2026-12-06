package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * The byte arrays are AD structures built field by field from the assigned-number formats a stack
 * delivers; no hardware was available in this workspace to capture a real advertisement.
 */
public class AdvDataTest {

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = (byte) values[i];
        }
        return out;
    }

    /** Flags 0x06, complete name "ESP32", Espressif manufacturer data, 180f service data, Tx -4 dBm. */
    private static final byte[] ESP32_ADVERTISEMENT = bytes(
            0x02, 0x01, 0x06,
            0x06, 0x09, 'E', 'S', 'P', '3', '2',
            0x07, 0xFF, 0xE5, 0x02, 0x01, 0x02, 0x03, 0x04,
            0x04, 0x16, 0x0F, 0x18, 0x57,
            0x02, 0x0A, 0xFC);

    @Test
    public void aTypicalAdvertisementParsesEveryFieldItCarries() {
        AdvData.Payload payload = AdvData.parse(ESP32_ADVERTISEMENT);

        assertEquals(Arrays.asList(0x06), payload.flags);
        assertEquals(Arrays.asList(-4), payload.txPower);
        assertEquals(1, payload.serviceData.size());
        assertEquals("180f", payload.serviceData.get(0).uuid);
        assertEquals(Arrays.asList((byte) 0x57), asList(payload.serviceData.get(0).data));
        assertEquals(1, payload.manufacturers.size());
        assertEquals(0x02E5, payload.manufacturers.get(0).companyId);
        assertEquals(Arrays.asList((byte) 1, (byte) 2, (byte) 3, (byte) 4),
                asList(payload.manufacturers.get(0).data));
        assertTrue(payload.services.isEmpty());
        assertTrue(!payload.isEmpty());
    }

    @Test
    public void theDescriptionReadsLikeTheScanRow() {
        List<String> lines = AdvData.parse(ESP32_ADVERTISEMENT).describe();

        assertEquals(Arrays.asList(
                "flags: 0x06 (LE General Discoverable · BR/EDR not supported)",
                "Tx power: -4 dBm",
                "manufacturer 0x02e5 (Espressif Systems): 01 02 03 04",
                "service data 180f: 57"), lines);
    }

    @Test
    public void serviceUuidsKeepTheirWidth() {
        List<String> short16 = AdvData.parse(bytes(0x03, 0x03, 0x0F, 0x18)).services;
        List<String> long32 = AdvData.parse(bytes(0x05, 0x05, 0x78, 0x56, 0x34, 0x12)).services;
        List<String> wide128 = AdvData.parse(bytes(0x11, 0x07,
                0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
                0x09, 0x0A, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10)).services;

        assertEquals(Arrays.asList("180f"), short16);
        assertEquals(Arrays.asList("12345678"), long32);
        assertEquals(Arrays.asList("100f0e0d-0c0b-0a09-0807-060504030201"), wide128);
    }

    @Test
    public void severalServiceUuidsInOneStructureAreAllKept() {
        assertEquals(Arrays.asList("180f", "180a"), AdvData.parse(bytes(0x05, 0x03, 0x0F, 0x18, 0x0A, 0x18)).services);
    }

    @Test
    public void anUnknownCompanyKeepsItsNumberAndLongDataIsCapped() {
        byte[] advertisement = bytes(0x17, 0xFF, 0x34, 0x12,
                1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20);
        List<String> lines = AdvData.parse(advertisement).describe();

        assertEquals(1, lines.size());
        assertEquals("manufacturer 0x1234: 01 02 03 04 05 06 07 08 09 0A 0B 0C … (20 B)", lines.get(0));
        assertNull(AdvData.companyName(0x1234));
    }

    @Test
    public void flagsWithNoBitsReadAsSuch() {
        assertEquals("flags: 0x00 (no bits set)", AdvData.parse(bytes(0x02, 0x01, 0x00)).describe().get(0));
    }

    @Test
    public void aTruncatedStructureStopsTheParseWithoutInventingFields() {
        // A flags field followed by a name structure that claims five bytes but supplies two.
        AdvData.Payload payload = AdvData.parse(bytes(0x02, 0x01, 0x06, 0x05, 0x09, 0x41));

        assertEquals(Arrays.asList(0x06), payload.flags);
        assertEquals(1, payload.describe().size());
    }

    @Test
    public void emptyAndMissingPayloadsDescribeNothing() {
        assertTrue(AdvData.parse(null).isEmpty());
        assertTrue(AdvData.parse(new byte[0]).isEmpty());
        assertTrue(AdvData.parse(bytes(0x00)).isEmpty());
        assertTrue(AdvData.parse(bytes(0x02, 0x01, 0x06)).describe().size() == 1);
    }

    private static List<Byte> asList(byte[] value) {
        List<Byte> out = new java.util.ArrayList<>();
        for (byte b : value) {
            out.add(b);
        }
        return out;
    }
}
