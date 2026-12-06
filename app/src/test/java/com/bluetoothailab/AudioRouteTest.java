package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.media.AudioDeviceInfo;

import org.junit.Test;

public class AudioRouteTest {

    /** The app's restated ids must still mean what the platform means by them. */
    @Test public void typeIdsMirrorThePlatform() {
        assertEquals(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioRoute.BUILTIN_SPEAKER);
        assertEquals(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioRoute.WIRED_HEADSET);
        assertEquals(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioRoute.WIRED_HEADPHONES);
        assertEquals(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioRoute.BLUETOOTH_SCO);
        assertEquals(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioRoute.BLUETOOTH_A2DP);
        assertEquals(AudioDeviceInfo.TYPE_USB_DEVICE, AudioRoute.USB_DEVICE);
        assertEquals(AudioDeviceInfo.TYPE_USB_HEADSET, AudioRoute.USB_HEADSET);
        assertEquals(AudioDeviceInfo.TYPE_HEARING_AID, AudioRoute.HEARING_AID);
        assertEquals(AudioDeviceInfo.TYPE_BLE_HEADSET, AudioRoute.BLE_HEADSET);
        assertEquals(AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioRoute.BLE_SPEAKER);
    }

    @Test public void bluetoothOutputsCountAsHeadsets() {
        assertTrue(AudioRoute.isHeadset(AudioRoute.BLUETOOTH_A2DP));
        assertTrue(AudioRoute.isHeadset(AudioRoute.BLUETOOTH_SCO));
        assertTrue(AudioRoute.isHeadset(AudioRoute.BLE_HEADSET));
        assertTrue(AudioRoute.isHeadset(AudioRoute.BLE_SPEAKER));
        assertTrue(AudioRoute.isHeadset(AudioRoute.HEARING_AID));
    }

    @Test public void everythingElseIsNotAHeadsets() {
        assertFalse(AudioRoute.isHeadset(AudioRoute.BUILTIN_SPEAKER));
        assertFalse(AudioRoute.isHeadset(AudioRoute.WIRED_HEADPHONES));
        assertFalse(AudioRoute.isHeadset(AudioRoute.USB_HEADSET));
        assertFalse(AudioRoute.isHeadset(0));
    }

    @Test public void speakerHasNoProductName() {
        assertEquals("this phone's speaker", AudioRoute.label(AudioRoute.BUILTIN_SPEAKER, null));
    }

    @Test public void productNameLeadsTheKind() {
        assertEquals("BtAILab Buds · Bluetooth media (A2DP)",
                AudioRoute.label(AudioRoute.BLUETOOTH_A2DP, "BtAILab Buds"));
        assertEquals("BtAILab Buds · Bluetooth call audio (SCO)",
                AudioRoute.label(AudioRoute.BLUETOOTH_SCO, "  BtAILab Buds  "));
    }

    @Test public void missingOrBlankNameFallsBackToTheKind() {
        assertEquals("Bluetooth media (A2DP)", AudioRoute.label(AudioRoute.BLUETOOTH_A2DP, null));
        assertEquals("BLE speaker", AudioRoute.label(AudioRoute.BLE_SPEAKER, "   "));
    }

    @Test public void unknownTypesStayReadable() {
        assertEquals("audio output", AudioRoute.kind(0));
    }

    @Test public void summaryWeatherBothRoutesArePresent() {
        java.util.List<AudioRoute.Output> outputs = java.util.Arrays.asList(
                new AudioRoute.Output(AudioRoute.BLUETOOTH_A2DP, "BtAILab Buds"),
                new AudioRoute.Output(AudioRoute.BLUETOOTH_SCO, "BtAILab Buds"),
                new AudioRoute.Output(AudioRoute.BUILTIN_SPEAKER, ""));
        String summary = AudioRoute.summary(outputs);
        assertTrue(summary.contains("Media (A2DP): BtAILab Buds · Bluetooth media (A2DP)"));
        assertTrue(summary.contains("Call audio (SCO): BtAILab Buds · Bluetooth call audio (SCO)"));
        assertTrue(summary.contains("currently has a Bluetooth audio route"));
        assertFalse(summary.contains("Settings › Bluetooth"));
    }

    @Test public void summarySaysWhatToDoWhenNoRouteExists() {
        java.util.List<AudioRoute.Output> outputs = java.util.Collections.singletonList(
                new AudioRoute.Output(AudioRoute.BUILTIN_SPEAKER, ""));
        String summary = AudioRoute.summary(outputs);
        assertTrue(summary.contains("Media (A2DP): not connected"));
        assertTrue(summary.contains("Call audio (SCO): not connected"));
        assertTrue(summary.contains("Pair the earbuds"));
        assertTrue(summary.contains("Settings › Bluetooth"));
    }

    @Test public void aBleHeadsetCountsAsAMediaRoute() {
        java.util.List<AudioRoute.Output> outputs = java.util.Collections.singletonList(
                new AudioRoute.Output(AudioRoute.BLE_HEADSET, "LE Buds"));
        String summary = AudioRoute.summary(outputs);
        assertTrue(summary.contains("Media (A2DP): LE Buds · BLE headset"));
        assertTrue(AudioRoute.hasHeadset(outputs));
        assertFalse(AudioRoute.hasHeadset(java.util.Collections.singletonList(
                new AudioRoute.Output(AudioRoute.BUILTIN_SPEAKER, ""))));
    }

    @Test public void anEmptyRouteListIsAnEmptySummaryNotACrash() {
        String summary = AudioRoute.summary(java.util.Collections.<AudioRoute.Output>emptyList());
        assertTrue(summary.contains("not connected"));
        assertFalse(AudioRoute.hasHeadset(null));
    }
}
