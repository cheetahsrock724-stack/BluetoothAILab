package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class DevicePanelTest {

    private static final String UUID = "6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01";

    @Test
    public void propertyBitsDecodeIntoTheOfferedOperations() {
        assertTrue(DevicePanel.control(UUID, DevicePanel.PROPERTY_READ).canRead());
        assertTrue(DevicePanel.control(UUID, DevicePanel.PROPERTY_WRITE).canWrite());
        assertTrue("write without response is still a write",
                DevicePanel.control(UUID, DevicePanel.PROPERTY_WRITE_NO_RESPONSE).canWrite());
        assertTrue(DevicePanel.control(UUID, DevicePanel.PROPERTY_NOTIFY).canSubscribe());
        assertTrue(DevicePanel.control(UUID, DevicePanel.PROPERTY_INDICATE).canSubscribe());
        assertFalse(DevicePanel.control(UUID, 0).canRead());
        assertFalse(DevicePanel.control(UUID, 0).canWrite());
        assertFalse(DevicePanel.control(UUID, 0).canSubscribe());
    }

    @Test
    public void aCharacteristicWithNothingStandardIsNotActionable() {
        assertFalse(DevicePanel.control(UUID, 0).actionable());
        assertFalse("broadcast and signed-write bits do not make a control", DevicePanel.control(UUID, 0x01 | 0x40).actionable());
        assertTrue(DevicePanel.control(UUID, DevicePanel.PROPERTY_READ).actionable());
    }

    @Test
    public void theSubtitleListsOperationsInAFixedOrder() {
        int all = DevicePanel.PROPERTY_READ | DevicePanel.PROPERTY_WRITE | DevicePanel.PROPERTY_NOTIFY;
        assertEquals("READ · WRITE · NOTIFY", DevicePanel.control(UUID, all).subtitle());
        assertEquals("READ", DevicePanel.control(UUID, DevicePanel.PROPERTY_READ).subtitle());
        assertEquals("no standard operations", DevicePanel.control(UUID, 0).subtitle());
    }

    @Test
    public void indicateIsNamedWhenNotifyIsNotAlsoSet() {
        assertEquals("INDICATE", DevicePanel.control(UUID, DevicePanel.PROPERTY_INDICATE).subtitle());
        assertEquals("NOTIFY", DevicePanel.control(UUID,
                DevicePanel.PROPERTY_INDICATE | DevicePanel.PROPERTY_NOTIFY).subtitle());
    }

    @Test
    public void labelsUseTheShortUuid() {
        assertEquals("6b1d0002", DevicePanel.control(UUID, 1).label());
        assertEquals("short", DevicePanel.control("short", 1).label());
        assertEquals("?", DevicePanel.control(null, 1).label());
    }

    @Test
    public void standardCharacteristicsAreTitledByName() {
        DevicePanel.Control battery = DevicePanel.control("00002a19-0000-1000-8000-00805f9b34fb",
                DevicePanel.PROPERTY_READ | DevicePanel.PROPERTY_NOTIFY);

        assertEquals("Battery Level", battery.title());
        assertEquals("2a19", battery.label());
        assertTrue(battery.standard());
        assertEquals("ENABLE NOTIFICATIONS Battery Level", DevicePanel.toggleLabel(battery, false));

        DevicePanel.Control custom = DevicePanel.control(UUID, DevicePanel.PROPERTY_READ);
        assertEquals(UUID.substring(0, 8), custom.title());
        assertEquals(custom.label(), custom.title());
        assertFalse(custom.standard());
    }

    @Test
    public void theNotificationButtonFollowsTheSubscriptionState() {
        DevicePanel.Control control = DevicePanel.control(UUID, DevicePanel.PROPERTY_NOTIFY);

        assertEquals("ENABLE NOTIFICATIONS 6b1d0002", DevicePanel.toggleLabel(control, false));
        assertEquals("DISABLE NOTIFICATIONS 6b1d0002", DevicePanel.toggleLabel(control, true));
    }

    @Test
    public void onlyActionableControlsAreKeptInTheDevicesOrder() {
        DevicePanel.Control first = DevicePanel.control("aaaaaaaa-1", DevicePanel.PROPERTY_READ);
        DevicePanel.Control empty = DevicePanel.control("bbbbbbbb-2", 0);
        DevicePanel.Control third = DevicePanel.control("cccccccc-3", DevicePanel.PROPERTY_WRITE);

        List<DevicePanel.Control> kept = DevicePanel.actionable(Arrays.asList(first, empty, third));

        assertEquals(2, kept.size());
        assertEquals("aaaaaaaa-1", kept.get(0).characteristicUuid);
        assertEquals("cccccccc-3", kept.get(1).characteristicUuid);
        assertTrue(DevicePanel.actionable(null).isEmpty());
    }
}
