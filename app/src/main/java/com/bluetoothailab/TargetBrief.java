package com.bluetoothailab;

/**
 * The themed wording the app uses when a device is selected: a "TARGET ACQUIRED" brief, the surface
 * it mapped, and the result of a run.
 *
 * <p>The wording is cosmetic; the actions behind HACK DEVICE are the ordinary, Android-allowed ones
 * this app already performs on hardware the user owns: connect, enumerate services and
 * characteristics, and read characteristics that expose READ. Plain Java so the exact text is unit
 * tested rather than assembled inline in the Activity.
 */
public final class TargetBrief {

    private TargetBrief() {
    }

    public static String acquired(String name, String address, String source, int rssi) {
        String target = name == null || name.trim().isEmpty() ? "(unnamed device)" : name;
        String signal = rssi == 0 ? "signal not reported" : rssi + " dBm";
        String brief = "TARGET ACQUIRED\n" + target + " · " + address + "\n" + source + " · " + signal + "\n";
        if (!"BLE".equals(source)) {
            return brief + "The authorized pass is BLE-only: this selection came from " + source
                    + ", which is not a GATT link, so the run cannot be started here.";
        }
        return brief + "The authorized pass connects, enumerates every service and characteristic, and reads"
                + " each characteristic that exposes READ.";
    }

    public static String surface(int services, int characteristics, int readable) {
        return "SURFACE: " + services + " service(s) · " + characteristics + " characteristic(s) · "
                + readable + " readable.";
    }

    public static String finished(int readable, int read) {
        if (readable == 0) {
            return "RUN COMPLETE: nothing here exposes READ; only the surface was mapped.";
        }
        return "RUN COMPLETE: " + read + " of " + readable + " readable value(s) returned.";
    }
}
