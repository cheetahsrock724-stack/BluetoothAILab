package com.bluetoothailab;

/**
 * Turns a {@code ScanCallback} failure code into advice, including the Android scan throttle.
 *
 * <p>Android reports a failed scan as a bare integer. Some codes have a real remedy (wait out the
 * throttle, clear the scanner registration), and telling a user "scan failed (5)" hides it. Plain
 * Java so the wording and the throttle flag are unit tested.
 *
 * <p>The numbers mirror {@code android.bluetooth.le.ScanCallback} for the codes the platform
 * documents publicly; newer code 5 ({@code SCAN_FAILED_SCANNING_TOO_FREQUENTLY}) is the documented
 * Android 14+ throttle signal.
 */
public final class ScanError {

    public static final int ALREADY_STARTED = 1;
    public static final int APPLICATION_REGISTRATION_FAILED = 2;
    public static final int INTERNAL_ERROR = 3;
    public static final int FEATURE_UNSUPPORTED = 4;
    public static final int SCANNING_TOO_FREQUENTLY = 5;

    /** What to tell the user, and whether waiting will actually fix it. */
    public static final class Explanation {
        public final String message;
        public final boolean throttled;

        Explanation(String message, boolean throttled) {
            this.message = message;
            this.throttled = throttled;
        }
    }

    private ScanError() {
    }

    public static Explanation explain(int code) {
        switch (code) {
            case ALREADY_STARTED:
                return new Explanation("A scan is already running; stop it before starting another.", false);
            case APPLICATION_REGISTRATION_FAILED:
                return new Explanation("Android refused the scan registration. Switch Bluetooth off and on, then try again.", false);
            case INTERNAL_ERROR:
                return new Explanation("Android's scanner reported an internal error. Try again in a moment.", false);
            case FEATURE_UNSUPPORTED:
                return new Explanation("This device reports that BLE scanning is not supported.", false);
            case SCANNING_TOO_FREQUENTLY:
                return new Explanation("Android is limiting scan starts (about 5 in 30 seconds). Wait 30 seconds, then start again.", true);
            default:
                return new Explanation("Android reported scan error " + code + ".", false);
        }
    }
}
