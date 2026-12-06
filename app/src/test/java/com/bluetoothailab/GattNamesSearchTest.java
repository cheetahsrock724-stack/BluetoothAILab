package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class GattNamesSearchTest {

    @Test public void anExactShortUuidFindsItsNameFirst() {
        List<GattNames.Entry> results = GattNames.search("0x2a19", 5);
        assertEquals("Battery Level", results.get(0).name);
        assertEquals("CHARACTERISTIC", results.get(0).kind);
    }

    @Test public void namesAreSearchedCaseInsensitively() {
        List<GattNames.Entry> results = GattNames.search("battery", 10);
        assertTrue(results.stream().anyMatch(e -> e.name.equals("Battery Level")));
        assertTrue(results.stream().anyMatch(e -> e.name.equals("Battery Service")));
    }

    @Test public void servicesComeBeforeCharacteristicsAtTheSameMatchQuality() {
        List<GattNames.Entry> results = GattNames.search("heart rate", 10);
        assertTrue(results.size() >= 2);
        assertEquals("SERVICE", results.get(0).kind);
    }

    @Test public void aBlankQueryReturnsNothingAndTheLimitIsHonoured() {
        assertTrue(GattNames.search("", 10).isEmpty());
        assertTrue(GattNames.search(null, 10).isEmpty());
        assertEquals(3, GattNames.search("battery", 3).size());
    }

    @Test public void aDescriptorCanBeFoundByItsUuid() {
        List<GattNames.Entry> results = GattNames.search("2902", 5);
        assertEquals("Client Characteristic Configuration", results.get(0).name);
        assertEquals("DESCRIPTOR", results.get(0).kind);
    }
}
