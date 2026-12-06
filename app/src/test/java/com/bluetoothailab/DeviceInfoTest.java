package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class DeviceInfoTest {

    private static String uuid(String shortHex) {
        return shortHex + "-0000-1000-8000-00805f9b34fb";
    }

    @Test
    public void theTargetsAreTheStandardIdentitySetInAFixedOrder() {
        List<String> targets = DeviceInfo.targets();
        assertEquals(8, targets.size());
        assertEquals(uuid("2a00"), targets.get(0));
        assertEquals(uuid("2a29"), targets.get(1));
        assertEquals(uuid("2a19"), targets.get(7));
    }

    @Test
    public void onlyReadableCharacteristicsAreTargetedAndTheOrderHolds() {
        List<String> readable = DeviceInfo.readableTargets(Arrays.asList(
                uuid("2a19"), uuid("2a26"), "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01"));

        assertEquals(Arrays.asList(uuid("2a26"), uuid("2a19")), readable);
        assertTrue(DeviceInfo.readableTargets(null).isEmpty());
        assertTrue(DeviceInfo.readableTargets(Arrays.asList(uuid("2a5f"))).isEmpty());
    }

    @Test
    public void theCardNamesEveryFieldAndDecodesItsValue() {
        Map<String, byte[]> values = new LinkedHashMap<>();
        values.put(uuid("2a00"), "BtAILab-ESP32".getBytes());
        values.put(uuid("2a29"), "Espressif".getBytes());
        values.put(uuid("2a26"), "1.2.0".getBytes());
        values.put(uuid("2a19"), new byte[] {87});

        assertEquals("BtAILab-ESP32 · A4:CF:12:34:56:78\n"
                + "Device Name: \"BtAILab-ESP32\"\n"
                + "Manufacturer Name String: \"Espressif\"\n"
                + "Firmware Revision String: \"1.2.0\"\n"
                + "Battery Level: 87 %", DeviceInfo.card("BtAILab-ESP32", "A4:CF:12:34:56:78", values));
    }

    @Test
    public void theCardFollowsTheTargetOrderNotTheMapOrder() {
        Map<String, byte[]> values = new LinkedHashMap<>();
        values.put(uuid("2a19"), new byte[] {50});
        values.put(uuid("2a00"), "A".getBytes());

        assertEquals("A · 00:00\nDevice Name: \"A\"\nBattery Level: 50 %",
                DeviceInfo.card("A", "00:00", values));
    }

    @Test
    public void failedReadsSaySoAndUndecodableValuesKeepTheirHex() {
        Map<String, byte[]> values = new LinkedHashMap<>();
        values.put(uuid("2a00"), null);
        values.put(uuid("2a25"), new byte[] {1, 0});

        assertEquals("A · 00:00\nDevice Name: read failed\nSerial Number String: 01 00 (2 B)",
                DeviceInfo.card("A", "00:00", values));
    }

    @Test
    public void aDeviceWithNothingReadableSaysSo() {
        assertEquals("A · 00:00\nNo standard identity characteristics were readable.",
                DeviceInfo.card("A", "00:00", new LinkedHashMap<>()));
        assertEquals("A · 00:00\nNo standard identity characteristics were readable.",
                DeviceInfo.card("A", "00:00", null));
    }
}
