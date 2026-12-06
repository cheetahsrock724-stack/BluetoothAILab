package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class ToneRunTest {

    /** A routing failure must not leave every later tap answered with "already playing". */
    @Test public void aThrowingToneStillReleasesTheFlag() throws Exception {
        ToneRun run = new ToneRun();
        final CountDownLatch reported = new CountDownLatch(1);
        final String[] failure = new String[1];
        assertTrue(run.start(new ToneRun.Work() {
            @Override public String play() {
                throw new IllegalStateException("no audio route");
            }
        }, new ToneRun.Report() {
            @Override public void onRoute(String route) {
                failure[0] = route;
                reported.countDown();
            }
        }));
        assertTrue(reported.await(5, TimeUnit.SECONDS));
        assertEquals("test tone could not start · IllegalStateException", failure[0]);
        assertFalse(run.running());

        final CountDownLatch second = new CountDownLatch(1);
        assertTrue(run.start(new ToneRun.Work() {
            @Override public String play() {
                return "this phone's speaker";
            }
        }, new ToneRun.Report() {
            @Override public void onRoute(String route) {
                assertEquals("this phone's speaker", route);
                second.countDown();
            }
        }));
        assertTrue(second.await(5, TimeUnit.SECONDS));
    }

    @Test public void onlyOneToneRunsAtATime() throws Exception {
        ToneRun run = new ToneRun();
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch reported = new CountDownLatch(1);
        assertTrue(run.start(new ToneRun.Work() {
            @Override public String play() {
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return "held";
            }
        }, new ToneRun.Report() {
            @Override public void onRoute(String route) {
                reported.countDown();
            }
        }));
        assertTrue(run.running());
        assertFalse(run.start(new ToneRun.Work() {
            @Override public String play() {
                return "never";
            }
        }, new ToneRun.Report() {
            @Override public void onRoute(String route) {
                throw new AssertionError("a second tone must not report a route");
            }
        }));
        release.countDown();
        assertTrue(reported.await(5, TimeUnit.SECONDS));
        assertFalse(run.running());
    }

    /** A listener that throws cannot happen after the flag is cleared, so later taps still work. */
    @Test public void aThrowingListenerCannotStickTheFlag() throws Exception {
        ToneRun run = new ToneRun();
        final CountDownLatch reported = new CountDownLatch(1);
        assertTrue(run.start(new ToneRun.Work() {
            @Override public String play() {
                return "route";
            }
        }, new ToneRun.Report() {
            @Override public void onRoute(String route) {
                reported.countDown();
                throw new IllegalStateException("listener failed");
            }
        }));
        assertTrue(reported.await(5, TimeUnit.SECONDS));
        assertFalse(run.running());
    }
}
