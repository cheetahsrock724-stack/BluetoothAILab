package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class GattNamesTest {

    private static String uuid(String shortHex) {
        return shortHex + "-0000-1000-8000-00805f9b34fb";
    }

    @Test
    public void sigUuidsAreNamedFromTheirFullAndShortForms() {
        assertEquals("Battery Level", GattNames.characteristicName(uuid("2a19")));
        assertEquals("Battery Level", GattNames.characteristicName(uuid("00002a19")));
        assertEquals("Battery Level", GattNames.characteristicName("2A19"));
        assertEquals("Device Name", GattNames.characteristicName(uuid("2a00")));
        assertEquals("Manufacturer Name", GattNames.characteristicName(uuid("2a29")));
        assertEquals("Heart Rate Measurement", GattNames.characteristicName(uuid("2a37")));
    }

    @Test
    public void servicesAreNamed() {
        assertEquals("Battery", GattNames.serviceName(uuid("180f")));
        assertEquals("Device Information", GattNames.serviceName(uuid("180a")));
        assertEquals("Generic Access", GattNames.serviceName(uuid("1800")));
        assertEquals("Human Interface Device", GattNames.serviceName(uuid("1812")));
    }

    @Test
    public void labelHelpersFallBackToTheShortFormTheAppShows() {
        assertEquals("Battery Level", GattNames.characteristicLabel(uuid("2a19")));
        assertEquals("2a5f", GattNames.characteristicLabel(uuid("00002a5f")));
        assertEquals("6b1d0002", GattNames.characteristicLabel("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01"));
        assertEquals("Client Characteristic Configuration · 2902", GattNames.descriptorLabel(uuid("2902")));
        assertEquals("6b1d0099-9a4f", GattNames.descriptorLabel("6b1d0099-9a4f"));
        assertEquals("BATTERY SERVICE · 180f", GattNames.serviceHeading(uuid("180f")));
        assertEquals("SERVICE · 6b1d0000", GattNames.serviceHeading("6b1d0000-9a4f"));
    }

    @Test
    public void descriptorsAreNamed() {
        assertEquals("Client Characteristic Configuration", GattNames.descriptorName(uuid("2902")));
        assertEquals("Characteristic User Description", GattNames.descriptorName(uuid("2901")));
        assertEquals("Characteristic Presentation Format", GattNames.descriptorName(uuid("2904")));
        assertNull(GattNames.descriptorName(uuid("2999")));
    }

    @Test
    public void unknownUuidsStayUnnamed() {
        assertNull(GattNames.characteristicName(uuid("6b1d0002")));
        assertNull(GattNames.serviceName(uuid("6b1d0000")));
        assertNull(GattNames.characteristicName("not-a-uuid"));
        assertNull(GattNames.characteristicName(null));
    }

    @Test
    public void aStandardUuidIsNotMistakenForAVendorOneWithTheSameHexDigits() {
        assertNull(GattNames.characteristicName("2a19-0000-1000-8000-00805f9b34fa"));
        assertEquals("2a19", GattNames.shortForm(uuid("2a19")));
    }

    @Test
    public void shortFormCondensesSigUuidsAndTrimsCustomOnes() {
        assertEquals("180f", GattNames.shortForm(uuid("180f")));
        assertEquals("6b1d0002", GattNames.shortForm("6b1d0002-9a4f-4d1c-8a3e-2f7c5d6e8b01"));
        assertEquals("?", GattNames.shortForm(null));
        assertEquals("  x ", GattNames.shortForm("  x "));
    }
}
