package com.bluetoothailab;

import java.util.Locale;

/**
 * Decides whether the selected device is something with a loudspeaker, and what to call it.
 *
 * <p>Two independent signals, because either can be the only one present: the Classic Bluetooth
 * class (the major class is AUDIO_VIDEO, and the minor class names headphones, a headset or a
 * speaker) and the service UUIDs an advertisement or a discovery broadcast carried (A2DP, AVRCP,
 * HFP, HSP). Plain Java so the classification is unit tested; nothing here claims the device will
 * actually accept audio - only Android's own media routing can decide that.
 */
public final class AudioTarget {

    static final int AUDIO_MAJOR = 0x04;
    private static final String[] AUDIO_SERVICES = {"110a", "110b", "1107", "1108", "110e", "110f", "1112", "111e", "111f"};

    private AudioTarget() {
    }

    /** A device is a playback candidate when its class is audio or it advertises an audio profile. */
    public static boolean looksLikeAudio(int majorDeviceClass, int deviceClass, String serviceUuids) {
        return majorDeviceClass == AUDIO_MAJOR || (deviceClass & 0x1f00) == 0x0400
                || serviceLooksLikeAudio(serviceUuids);
    }

    /** True when a comma-separated UUID list contains A2DP, AVRCP, HFP or HSP. */
    public static boolean serviceLooksLikeAudio(String serviceUuids) {
        if (serviceUuids == null || serviceUuids.isEmpty()) {
            return false;
        }
        for (String raw : serviceUuids.split(",")) {
            String uuid = raw.trim().toLowerCase(Locale.US);
            String shortForm = uuid.length() == 4 ? uuid : uuid.length() >= 8 ? uuid.substring(4, 8) : "";
            for (String audio : AUDIO_SERVICES) {
                if (audio.equals(shortForm)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** What to call the thing the tone will be sent to, from the Bluetooth class. */
    public static String label(int majorDeviceClass, int deviceClass) {
        switch (deviceClass) {
            case 0x0418: return "headphones";
            case 0x0414: return "headset";
            case 0x0408: return "hands-free";
            case 0x0404: return "speaker";
            case 0x041c: return "portable speaker";
            case 0x0428: return "hi-fi audio";
            case 0x0420: return "car audio";
            default: return majorDeviceClass == AUDIO_MAJOR ? "audio device" : "device";
        }
    }
}
