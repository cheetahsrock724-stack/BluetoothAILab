package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LinkQualityTest {

    @Test public void impossibleValuesAreIgnored() {
        LinkQuality quality = new LinkQuality();
        quality.add(0);
        quality.add(12);
        quality.add(-128);
        assertTrue(quality.isEmpty());
    }

    @Test public void samplesReportLatestRangeAndAverage() {
        LinkQuality quality = new LinkQuality();
        quality.add(-70);
        quality.add(-60);
        quality.add(-50);
        assertEquals(3, quality.count());
        assertEquals(-50, quality.latest());
        assertEquals(-70, quality.min());
        assertEquals(-50, quality.max());
        assertEquals(-60.0, quality.average(), 0.001);
        assertTrue(quality.describe().contains("latest -50 dBm"));
    }

    @Test public void theCapKeepsTheNewestSamples() {
        LinkQuality quality = new LinkQuality();
        for (int i = 0; i < LinkQuality.MAX_SAMPLES + 5; i++) {
            quality.add(-40 - (i % 40));
        }
        assertEquals(LinkQuality.MAX_SAMPLES, quality.count());
    }

    @Test public void emptyQualitySaysHowToSample() {
        assertTrue(new LinkQuality().describe().contains("SAMPLE RSSI"));
    }
}
