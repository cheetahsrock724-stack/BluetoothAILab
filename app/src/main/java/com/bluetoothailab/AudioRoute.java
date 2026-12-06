package com.bluetoothailab;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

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

    /** One output as Android reported it, kept free of Android types so the rules stay testable. */
    static final class Output {
        final int type;
        final String name;

        Output(int type, String name) {
            this.type = type;
            this.name = name == null ? "" : name.trim();
        }

        String label() {
            return AudioRoute.label(type, name);
        }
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

    /**
     * The two routes a headset can offer, and what to do when neither is there. This is the only
     * place the app explains why a test tone could stay silent, so it names the route Android has
     * and the Android setting that creates one.
     */
    static String summary(List<Output> outputs) {
        Output media = first(outputs, BLUETOOTH_A2DP);
        if (media == null) {
            media = first(outputs, BLE_HEADSET);
        }
        if (media == null) {
            media = first(outputs, BLE_SPEAKER);
        }
        Output call = first(outputs, BLUETOOTH_SCO);
        StringBuilder text = new StringBuilder();
        text.append("Media (A2DP): ").append(media == null ? "not connected" : media.label());
        text.append("\nCall audio (SCO): ").append(call == null ? "not connected" : call.label());
        if (hasHeadset(outputs)) {
            text.append("\nAndroid currently has a Bluetooth audio route, so the test tone is offered "
                    + "to it first. If it stays silent, check media volume.");
        } else {
            text.append("\nAndroid has no Bluetooth audio route yet. Pair the earbuds in Android "
                    + "Settings › Bluetooth (not only in this app), then reopen this screen.");
        }
        return text.toString();
    }

    /** The same summary with Android resources, for the screen; the English method above stays for tests. */
    static String summary(Context context, List<Output> outputs) {
        Output media = first(outputs, BLUETOOTH_A2DP);
        if (media == null) {
            media = first(outputs, BLE_HEADSET);
        }
        if (media == null) {
            media = first(outputs, BLE_SPEAKER);
        }
        Output call = first(outputs, BLUETOOTH_SCO);
        String text = context.getString(R.string.audio_summary,
                media == null ? context.getString(R.string.audio_not_connected) : label(context, media.type, media.name),
                call == null ? context.getString(R.string.audio_not_connected) : label(context, call.type, call.name));
        return text + "\n" + context.getString(hasHeadset(outputs) ? R.string.audio_route_present : R.string.audio_route_absent);
    }

    static String label(Context context, int type, String product) {
        String name = product == null ? "" : product.trim();
        String kind = kind(context, type);
        return name.isEmpty() ? kind : name + " · " + kind;
    }

    static String kind(Context context, int type) {
        if (type == BUILTIN_SPEAKER) return context.getString(R.string.audio_kind_speaker);
        if (type == BLUETOOTH_A2DP) return context.getString(R.string.audio_kind_a2dp);
        if (type == BLUETOOTH_SCO) return context.getString(R.string.audio_kind_sco);
        if (type == BLE_HEADSET) return context.getString(R.string.audio_kind_ble_headset);
        if (type == BLE_SPEAKER) return context.getString(R.string.audio_kind_ble_speaker);
        if (type == HEARING_AID) return context.getString(R.string.audio_kind_hearing);
        if (type == WIRED_HEADPHONES || type == WIRED_HEADSET) return context.getString(R.string.audio_kind_wired);
        if (type == USB_HEADSET || type == USB_DEVICE) return context.getString(R.string.audio_kind_usb);
        return context.getString(R.string.audio_kind_other);
    }

    static boolean hasHeadset(List<Output> outputs) {
        if (outputs == null) {
            return false;
        }
        for (Output output : outputs) {
            if (isHeadset(output.type)) {
                return true;
            }
        }
        return false;
    }

    private static Output first(List<Output> outputs, int type) {
        if (outputs == null) {
            return null;
        }
        for (Output output : outputs) {
            if (output.type == type) {
                return output;
            }
        }
        return null;
    }
}
