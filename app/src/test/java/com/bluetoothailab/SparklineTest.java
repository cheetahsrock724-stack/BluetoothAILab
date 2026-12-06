package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class SparklineTest {

    private static NotificationStream.Point point(long at, double value) {
        // Point's constructor is package-private, so the test can build samples directly.
        return new NotificationStream.Point(at, value);
    }

    @Test public void emptyInputDrawsNothing() {
        assertEquals("", Sparkline.of(new ArrayList<>(), 10));
        assertEquals("", Sparkline.of(null, 10));
        assertEquals("", Sparkline.of(Arrays.asList(point(1, 5)), 0));
    }

    @Test public void aFlatLineSitsInTheMiddle() {
        String line = Sparkline.of(Arrays.asList(point(1, 7), point(2, 7), point(3, 7)), 10);
        assertEquals("▅▅▅", line);
    }

    @Test public void theHighestAndLowestValuesUseTheEndLevels() {
        String line = Sparkline.of(Arrays.asList(point(1, 0), point(2, 10)), 10);
        assertEquals('▁', line.charAt(0));
        assertEquals('█', line.charAt(1));
    }

    @Test public void theWidthKeepsOnlyTheNewestPoints() {
        List<NotificationStream.Point> points = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            points.add(point(i, i));
        }
        String line = Sparkline.of(points, 5);
        assertEquals(5, line.length());
        assertTrue(line.endsWith("█"));
    }
}
