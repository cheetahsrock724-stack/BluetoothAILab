package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RecentDevicesTest {

    private static RecentDevices.Entry entry(String name, String address) {
        return new RecentDevices.Entry(name, address, "BLE", -55, 1000, BondState.NONE);
    }

    @Test public void addingTheSameAddressRefreshesItToTheTop() {
        RecentDevices devices = new RecentDevices();
        devices.add(entry("Old", "AA:BB"));
        devices.add(entry("Other", "CC:DD"));
        devices.add(entry("New name", "aa:bb"));
        assertEquals(2, devices.size());
        assertEquals("New name", devices.entries().get(0).name);
        assertEquals("CC:DD", devices.entries().get(1).address);
    }

    @Test public void theOldestEntriesFallOffAtTheCap() {
        RecentDevices devices = new RecentDevices();
        for (int i = 0; i < RecentDevices.MAX + 3; i++) {
            devices.add(entry("Device " + i, "00:" + i));
        }
        assertEquals(RecentDevices.MAX, devices.size());
        assertEquals("Device " + (RecentDevices.MAX + 2), devices.entries().get(0).name);
    }

    @Test public void namesWithTabsAndNewlinesSurviveTheRoundTrip() {
        RecentDevices devices = new RecentDevices();
        devices.add(new RecentDevices.Entry("Odd\tname\nwith\\slashes", "AA:BB", "NEWLY DISCOVERED", -70, 123456, BondState.BONDED));
        RecentDevices restored = RecentDevices.decode(devices.encode());
        assertEquals(1, restored.size());
        RecentDevices.Entry entry = restored.entries().get(0);
        assertEquals("Odd\tname\nwith\\slashes", entry.name);
        assertEquals("AA:BB", entry.address);
        assertEquals("NEWLY DISCOVERED", entry.source);
        assertEquals(-70, entry.rssi);
        assertEquals(123456, entry.lastSeen);
        assertEquals(BondState.BONDED, entry.bond);
    }

    @Test public void corruptLinesAreSkippedRatherThanCrashing() {
        RecentDevices restored = RecentDevices.decode("AA:BB\tName\tBLE\t-50\t100\t10\nbroken\nCC:DD\tTwo\tPAIRED\t0\t200\t12");
        assertEquals(2, restored.size());
        assertEquals("AA:BB", restored.entries().get(0).address);
        assertEquals("CC:DD", restored.entries().get(1).address);
        assertTrue(RecentDevices.decode(null).isEmpty());
    }

    @Test public void anEmptyAddressIsNotRemembered() {
        RecentDevices devices = new RecentDevices();
        devices.add(new RecentDevices.Entry("No address", "  ", "BLE", 0, 1, BondState.NONE));
        assertTrue(devices.isEmpty());
    }
}
