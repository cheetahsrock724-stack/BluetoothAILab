package com.bluetoothailab;

/**
 * Names the audio output Android actually routed to.
 *
 * <p>Only integer device types cross this boundary, so the rules are plain Java and testable on
 * the JVM. The wording matters: the tone screen must not tell someone their earbuds played when
 * Android sent the sound to the phone's speaker.
 *
 * <p>The type ids are restated here with the values of {@code android.media.AudioDeviceInfo}
 * because the BLE and hearing-aid ones are newer than this app's minimum SDK; comparing a plain
 * int needs no API level, and {@code AudioRouteTest} checks every id against the platform constant.
 */
final class AudioRoute {

    static final int BUILTIN_SPEAKER = 2;
    static final int WIRED_HEADSET = 3;
    static final int WIRED_HEADPHONES = 4;
    static final int BLUETOOTH_SCO = 7;
    static final int BLUETOOTH_A2DP = 8;
    static final int USB_DEVICE = 11;
    static final int USB_HEADSET = 22;
    static final int HEARING_AID = 23;
    static final int BLE_HEADSET = 26;
    static final int BLE_SPEAKER = 27;

    private AudioRoute() {
    }

    /** True for every output Android can treat as a Bluetooth headset or speaker. */
    static boolean isHeadset(int type) {
        return type == BLUETOOTH_A2DP
                || type == BLUETOOTH_SCO
                || type == HEARING_AID
                || type == BLE_HEADSET
                || type == BLE_SPEAKER;
    }

    /** "Product · kind", or just the kind when the route reports no product name. */
    static String label(int type, String product) {
        String name = product == null ? "" : product.trim();
        String kind = kind(type);
        return name.isEmpty() ? kind : name + " · " + kind;
    }

    static String kind(int type) {
        if (type == BUILTIN_SPEAKER) {
            return "this phone's speaker";
        }
        if (type == BLUETOOTH_A2DP) {
            return "Bluetooth media (A2DP)";
        }
        if (type == BLUETOOTH_SCO) {
            return "Bluetooth call audio (SCO)";
        }
        if (type == BLE_HEADSET) {
            return "BLE headset";
        }
        if (type == BLE_SPEAKER) {
            return "BLE speaker";
        }
        if (type == HEARING_AID) {
            return "hearing aid";
        }
        if (type == WIRED_HEADPHONES || type == WIRED_HEADSET) {
            return "wired headphones";
        }
        if (type == USB_HEADSET || type == USB_DEVICE) {
            return "USB audio";
        }
        return "audio output";
    }
}
