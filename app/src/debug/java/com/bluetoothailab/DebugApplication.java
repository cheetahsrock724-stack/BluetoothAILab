package com.bluetoothailab;

import android.app.Application;

/** Debug-only application: registers the scripted peripheral before any Activity starts. */
public class DebugApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        DebugHooks.install(new DebugHooks.Hook() {
            @Override
            public boolean available() {
                return true;
            }

            @Override
            public void attach(MainActivity activity) {
                try {
                    VirtualPeripheral.attach(activity);
                } catch (Exception error) {
                    throw new IllegalStateException(error);
                }
            }
        });
    }
}
