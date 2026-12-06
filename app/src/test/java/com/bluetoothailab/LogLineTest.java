package com.bluetoothailab;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LogLineTest {

    @Test public void splitsTheStampFromTheMessage() {
        assertEquals("17:58:08", LogLine.time("17:58:08  App opened; foreground-only."));
        assertEquals("App opened; foreground-only.",
                LogLine.body("17:58:08  App opened; foreground-only."));
    }

    @Test public void keepsTheWholeEntryWhenThereIsNoStamp() {
        assertEquals("", LogLine.time("No stamp here."));
        assertEquals("No stamp here.", LogLine.body("No stamp here."));
    }

    @Test public void keepsInnerSpacingAndLaterStamps() {
        assertEquals("Read: 01 02 · 09:00:00",
                LogLine.body("09:00:00  Read: 01 02 · 09:00:00"));
    }

    @Test public void handlesSingleSpaceAndNull() {
        assertEquals("one space", LogLine.body("10:11:12 one space"));
        assertEquals("", LogLine.time(null));
        assertEquals("", LogLine.body(null));
    }

    @Test public void ignoresSomethingThatOnlyLooksLikeATime() {
        assertEquals("", LogLine.time("1:2:3 not a stamp"));
        assertEquals("1:2:3 not a stamp", LogLine.body("1:2:3 not a stamp"));
    }
}
