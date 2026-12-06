package com.bluetoothailab;

/**
 * Runs the test jingle on a background thread, one tone at a time.
 *
 * <p>The flag is released in a {@code finally} block, so a routing failure cannot leave the app
 * answering every later tap with "a test tone is already playing". Plain Java, so the flag can be
 * checked on the JVM without an audio device.
 */
final class ToneRun {

    interface Work {
        /** Plays the tone and returns the route report to show. */
        String play();
    }

    interface Report {
        void onRoute(String route);
    }

    private volatile boolean running;

    boolean running() {
        return running;
    }

    /**
     * Starts one tone and returns false when one is already playing. The work may throw; the flag
     * is still cleared and the failure is reported instead of a route.
     */
    boolean start(final Work work, final Report report) {
        synchronized (this) {
            if (running) {
                return false;
            }
            running = true;
        }
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                String route;
                try {
                    route = work.play();
                } catch (RuntimeException e) {
                    route = "test tone could not start · " + e.getClass().getSimpleName();
                } finally {
                    running = false;
                }
                report.onRoute(route);
            }
        }, "test-tone");
        try {
            thread.start();
        } catch (RuntimeException e) {
            running = false;
            report.onRoute("test tone could not start · " + e.getClass().getSimpleName());
        }
        return true;
    }
}
