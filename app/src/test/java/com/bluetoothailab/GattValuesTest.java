package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class GattValuesTest {

    private static String uuid(String shortHex) {
        return shortHex + "-0000-1000-8000-00805f9b34fb";
    }

    private static String decode(String shortHex, int... bytes) {
        byte[] value = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            value[i] = (byte) bytes[i];
        }
        return GattValues.decode(uuid(shortHex), value);
    }

    @Test
    public void batteryLevelIsAPercentageAndImpossibleValuesFallBack() {
        assertEquals("87 %", decode("2a19", 87));
        assertEquals("100 %", decode("2a19", 100));
        assertEquals("0 %", decode("2a19", 0));
        assertNull("a battery above 100 % is not a reading", decode("2a19", 101));
        assertNull(decode("2a19"));
    }

    @Test
    public void heartRateHandlesBothRateWidths() {
        assertEquals("72 bpm", decode("2a37", 0x00, 72));
        assertEquals("300 bpm", decode("2a37", 0x01, 0x2C, 0x01));
        assertNull("a zero rate is not a reading", decode("2a37", 0x00, 0));
        assertNull("flags promise two bytes but only one arrived", decode("2a37", 0x01, 0x2C));
    }

    @Test
    public void heartRateSkipsEnergyExpendedBeforeReadingRrIntervals() {
        // uint8 rate 60, energy expended present, then one RR of 1024 ticks = exactly 1000 ms.
        assertEquals("60 bpm · RR 1000 ms", decode("2a37", 0x18, 60, 0x10, 0x00, 0x00, 0x04));
    }

    @Test
    public void temperatureIsHundredthsOfADegreeAndSigned() {
        assertEquals("23.45 °C", decode("2a6e", 0x29, 0x09));
        assertEquals("-5.00 °C", decode("2a6e", 0x0C, 0xFE));
        assertEquals("23.45 °C", decode("2a1f", 0x29, 0x09));
        assertEquals("74.21 °F", decode("2a20", 0xFD, 0x1C));
        assertNull(decode("2a6e", 0x29));
    }

    @Test
    public void humidityAndPressureCarryTheirUnits() {
        assertEquals("45.50 %RH", decode("2a6f", 0xC6, 0x11));
        assertNull("humidity above 100 % is not a reading", decode("2a6f", 0x11, 0x27));
        // 101330 units of 0.1 Pa, little endian.
        assertEquals("101.33 hPa", decode("2a6d", 0xD2, 0x8B, 0x01, 0x00));
        assertNull(decode("2a6d", 0xA2, 0x80));
    }

    @Test
    public void dateTimeReadsTheSevenFields() {
        assertEquals("2026-12-06 09:30:15", decode("2a08", 0xEA, 0x07, 12, 6, 9, 30, 15));
        assertNull("month 13 does not exist", decode("2a08", 0xEA, 0x07, 13, 6, 9, 30, 15));
        assertNull("hour 24 does not exist", decode("2a08", 0xEA, 0x07, 12, 6, 24, 30, 15));
        assertNull("six bytes are not a date", decode("2a08", 0xEA, 0x07, 12, 6, 9, 30));
    }

    @Test
    public void currentTimeNeedsItsFullTenBytes() {
        assertEquals("2026-12-06 09:30:15",
                decode("2a2b", 0xEA, 0x07, 12, 6, 9, 30, 15, 0x06, 0x00, 0x00));
        assertEquals("2026-12-06 09:30:15", decode("2a2b", 0xEA, 0x07, 12, 6, 9, 30, 15, 0x06, 0x00, 0x00));
        assertNull(decode("2a2b", 0xEA, 0x07, 12, 6, 9, 30, 15));
    }

    @Test
    public void smallEnumsReadAsWords() {
        assertEquals("Mild alert", decode("2a06", 1));
        assertEquals("High alert", decode("2a06", 2));
        assertNull("alert level 3 is unassigned", decode("2a06", 3));
        assertEquals("Chest", decode("2a38", 1));
        assertEquals("Wrist", decode("2a38", 2));
        assertEquals("Foot", decode("2a38", 6));
        assertNull("7 is not an assigned sensor location", decode("2a38", 7));
    }

    @Test
    public void txPowerIsSignedDecibels() {
        assertEquals("-4 dBm", decode("2a07", 0xFC));
        assertEquals("0 dBm", decode("2a07", 0));
        assertNull(decode("2a07"));
    }

    @Test
    public void weightHandlesBothUnitFlags() {
        assertEquals("72.500 kg", decode("2a9d", 0x00, 0xA4, 0x38));
        assertEquals("159.83 lb", decode("2a9d", 0x01, 0x6F, 0x3E));
        assertNull(decode("2a9d", 0x00, 0xA4));
    }

    @Test
    public void nameStringsAreQuotedTextAndControlBytesFallBack() {
        byte[] name = "BtAILab-ESP32".getBytes();
        assertEquals("\"BtAILab-ESP32\"", GattValues.decode(uuid("2a00"), name));
        assertEquals("\"Espressif\"", GattValues.decode(uuid("2a29"), "Espressif".getBytes()));
        assertNull("a control byte is not a name", decode("2a00", 0x01));
        assertNull("an empty value is not a name", decode("2a00"));
        assertNull("invalid UTF-8 is not a name", GattValues.decode(uuid("2a00"), new byte[] {(byte) 0xC3, 0x28}));
    }

    @Test
    public void unknownUuidsAndWrongLengthsFallBackToHex() {
        assertNull(GattValues.decode("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01", new byte[] {1, 2, 3}));
        assertNull(GattValues.decode(null, new byte[] {1}));
        assertNull(GattValues.decode(uuid("2a19"), null));
        assertNull("2a5f is named but not decoded", GattValues.decode(uuid("2a5f"), new byte[] {1, 2}));
    }
}
