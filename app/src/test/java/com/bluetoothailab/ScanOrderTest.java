package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class ScanOrderTest {

    private static int[] sortedRssi(int... values) {
        List<Integer> rows = new ArrayList<>();
        for (int value : values) {
            rows.add(value);
        }
        Collections.sort(rows, (a, b) -> ScanOrder.compare(a, 0, b, 0));
        int[] out = new int[rows.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = rows.get(i);
        }
        return out;
    }

    @Test public void strongestComesFirst() {
        assertEquals(true, java.util.Arrays.equals(new int[] {-40, -60, -90}, sortedRssi(-60, -90, -40)));
    }

    @Test public void anUnreportedSignalSortsLast() {
        assertEquals(true, java.util.Arrays.equals(new int[] {-40, -80, 0}, sortedRssi(0, -40, -80)));
        assertTrue(ScanOrder.compare(0, 10, -95, 0) > 0);
        assertTrue(ScanOrder.compare(-95, 0, 0, 10) < 0);
    }

    @Test public void equalSignalFavoursTheMoreRecentSighting() {
        assertTrue(ScanOrder.compare(-55, 2000, -55, 1000) < 0);
        assertTrue(ScanOrder.compare(-55, 1000, -55, 2000) > 0);
        assertEquals(0, ScanOrder.compare(-55, 1000, -55, 1000));
        assertEquals(0, ScanOrder.compare(0, 5, 0, 5));
    }
}
