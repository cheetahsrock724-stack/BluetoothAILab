package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ToneTraceTest {

    @Test public void emptyTraceHasNoDiagnosticText() {
        assertEquals("", ToneTrace.empty().format());
    }

    @Test public void traceShowsOutputAcceptanceAttemptsAndFinalRoute() {
        ToneTrace trace = new ToneTrace();
        trace.output("Buds · Bluetooth media (A2DP) (#12)", true);
        trace.output("Buds · Bluetooth call audio (SCO) (#13)", false);
        trace.attempt("Bluetooth media · preferred", "this phone's speaker");
        trace.attempt("Bluetooth call audio · preferred", "failed · no SCO output");
        trace.finalRoute("this phone's speaker");

        String text = trace.format();
        assertTrue(text, text.contains("Buds · music mode (A2DP) (#12)"));
        assertTrue(text, text.contains("App request: accepted"));
        assertTrue(text, text.contains("Buds · call mode (SCO) (#13)"));
        assertTrue(text, text.contains("App request: rejected"));
        assertTrue(text, text.contains("Bluetooth media · preferred → phone speaker"));
        assertTrue(text, text.contains("Bluetooth call audio · preferred → failed: no SCO output"));
        assertTrue(text, text.contains("Final: phone speaker"));
        assertTrue(text, text.contains("Accepted: Android agreed to try that device."));
    }
}
