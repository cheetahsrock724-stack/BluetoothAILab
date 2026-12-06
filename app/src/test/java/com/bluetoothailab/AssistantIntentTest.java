package com.bluetoothailab;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AssistantIntentTest {

    @Test public void recognisesAnAuthorizedHackRequest() {
        assertTrue(AssistantIntent.wantsHack("hack this device"));
        assertTrue(AssistantIntent.wantsHack("run the hack"));
        assertTrue(AssistantIntent.wantsHack("exploit the target"));
        assertTrue(AssistantIntent.wantsHack("hackear este dispositivo"));
    }

    @Test public void doesNotHijackAnExplanationRequest() {
        assertFalse(AssistantIntent.wantsHack("explain the hack results"));
        assertFalse(AssistantIntent.wantsHack("how do I hack this device"));
        assertFalse(AssistantIntent.wantsHack("Explain selected device and available services"));
        assertFalse(AssistantIntent.wantsHack(null));
    }
}
