package com.bluetoothailab;

/** Result of the on-demand Bluetooth media check, kept as plain text for the screen. */
final class AudioCheck {

    private final boolean mediaOn;
    private final String devices;
    private final boolean routeKnown;
    private final int routeType;
    private final String routeLabel;
    private final boolean busy;
    private final String error;

    private AudioCheck(boolean mediaOn, String devices, boolean routeKnown, int routeType,
                       String routeLabel, boolean busy, String error) {
        this.mediaOn = mediaOn;
        this.devices = devices;
        this.routeKnown = routeKnown;
        this.routeType = routeType;
        this.routeLabel = routeLabel;
        this.busy = busy;
        this.error = error;
    }

    static AudioCheck of(boolean mediaOn, String devices, boolean routeKnown,
                         int routeType, String routeLabel) {
        return new AudioCheck(mediaOn, devices, routeKnown, routeType, routeLabel, false, null);
    }

    static AudioCheck busy() {
        return new AudioCheck(false, "", false, 0, "", true, null);
    }

    static AudioCheck error(String message) {
        return new AudioCheck(false, "", false, 0, "", false, message);
    }

    boolean mediaOn() {
        return mediaOn;
    }

    String summary() {
        if (busy) {
            return "An audio check is already running.";
        }
        if (error != null) {
            return "Could not check audio: " + error;
        }
        StringBuilder text = new StringBuilder();
        String names = plain(devices);
        text.append("Media audio: ")
                .append(mediaOn ? "ON — " + names
                        : "OFF — Android reports no Bluetooth music connection.");
        text.append("\nEarbuds for music: ")
                .append(mediaOn ? "YES — " + names
                        : "NO — pair them in Android Settings and turn on Media audio.");
        text.append("\nPhone speaker selected: ");
        if (!routeKnown) {
            text.append("UNKNOWN — Android did not report the current media route.");
        } else if (routeType == AudioRoute.BUILTIN_SPEAKER) {
            text.append("YES — Android is sending media to the phone speaker.");
        } else {
            text.append("NO — Android is using ").append(plain(routeLabel)).append('.');
        }
        text.append("\n\nMedia audio means the Bluetooth music connection, not just pairing.");
        text.append("\nThe speaker check is a silent route probe; it does not play the jingle.");
        return text.toString();
    }

    private static String plain(String text) {
        return text == null ? "" : text
                .replace("Bluetooth media (A2DP)", "music mode (A2DP)")
                .replace("Bluetooth call audio (SCO)", "call mode (SCO)")
                .replace("this phone's speaker", "phone speaker");
    }
}
