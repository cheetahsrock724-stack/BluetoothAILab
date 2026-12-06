package com.bluetoothailab;

/**
 * Release-safe hook for the debug-only virtual peripheral.
 *
 * <p>Release code only sees this registry and never a debug class name. The debug source set's
 * {@code DebugApplication} installs a hook at startup; in release nothing installs one, so
 * {@link #available()} is false and no peripheral can be attached.
 */
final class DebugHooks {

    interface Hook {
        boolean available();

        void attach(MainActivity activity);
    }

    private static Hook hook;

    private DebugHooks() {
    }

    static void install(Hook installed) {
        hook = installed;
    }

    static boolean available() {
        return hook != null && hook.available();
    }

    static void attach(MainActivity activity) {
        if (hook != null) {
            hook.attach(activity);
        }
    }
}
