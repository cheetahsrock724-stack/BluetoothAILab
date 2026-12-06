package com.bluetoothailab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.Before;
import org.junit.Test;

public class GattOperationQueueTest {

    private static final long TIMEOUT_MS = 8000;

    private final FakeScheduler scheduler = new FakeScheduler();
    private final RecordingListener listener = new RecordingListener();
    private final List<String> started = new ArrayList<>();

    private GattOperationQueue queue;

    @Before
    public void setUp() {
        queue = new GattOperationQueue(TIMEOUT_MS, scheduler, listener);
    }

    private GattOperationQueue.Task task(String kind, UUID uuid, String label) {
        return new GattOperationQueue.Task(kind, uuid, label, new Runnable() {
            @Override
            public void run() {
                started.add(label);
            }
        });
    }

    @Test
    public void runsOneOperationAtATimeInOrder() {
        queue.enqueue(task("read", UUID.randomUUID(), "read-a"));
        queue.enqueue(task("write", UUID.randomUUID(), "write-b"));
        queue.enqueue(task("read", UUID.randomUUID(), "read-c"));

        assertEquals(Arrays.asList("read-a"), started);
        assertEquals(2, queue.pendingCount());
        assertEquals("read-a", queue.currentLabel());
        assertEquals(1, scheduler.size());

        assertTrue(queue.complete(true, "done"));
        assertEquals(Arrays.asList("read-a", "write-b"), started);
        assertEquals(1, queue.pendingCount());

        assertTrue(queue.complete(true, "done"));
        assertTrue(queue.complete(true, "done"));
        assertEquals(Arrays.asList("read-a", "write-b", "read-c"), started);
        assertFalse(queue.isBusy());
        assertEquals(0, scheduler.size());
    }

    @Test
    public void requestsTheConfiguredTimeout() {
        queue.enqueue(task("read", UUID.randomUUID(), "read-a"));

        assertEquals(1, scheduler.delays.size());
        assertEquals(TIMEOUT_MS, scheduler.delays.get(0).longValue());
    }

    @Test
    public void timeoutFailsTheRunningOperationAndStartsTheNext() {
        queue.enqueue(task("read", UUID.randomUUID(), "read-a"));
        queue.enqueue(task("read", UUID.randomUUID(), "read-b"));

        scheduler.fire();

        assertEquals(Arrays.asList("read-a", "read-b"), started);
        assertEquals(1, listener.failures.size());
        assertTrue(listener.failures.get(0).startsWith("read-a: timed out after 8s"));
        assertEquals("read-b", queue.currentLabel());
    }

    @Test
    public void completionCancelsTheTimeout() {
        queue.enqueue(task("read", UUID.randomUUID(), "read-a"));
        assertTrue(queue.complete(true, "value received"));

        assertEquals(0, scheduler.size());
        scheduler.fire();
        assertTrue(listener.failures.isEmpty());
    }

    @Test
    public void staleTimeoutTokenDoesNotFailTheNextOperation() {
        queue.enqueue(task("read", UUID.randomUUID(), "read-a"));
        queue.enqueue(task("read", UUID.randomUUID(), "read-b"));
        assertTrue(queue.complete(true, "value received"));

        queue.onTimeout(1); // token belonging to read-a's already-cancelled timer

        assertTrue(listener.failures.isEmpty());
        assertEquals("read-b", queue.currentLabel());
    }

    @Test
    public void staleCallbackForAnEarlierCharacteristicIsRejected() {
        UUID first = UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb");
        UUID second = UUID.fromString("00002a01-0000-1000-8000-00805f9b34fb");
        queue.enqueue(task("read", first, "read-first"));
        queue.enqueue(task("read", second, "read-second"));

        scheduler.fire(); // read-first times out, read-second starts

        assertEquals("read-second", queue.currentLabel());
        assertFalse(queue.inFlight("read", first));
        assertFalse(queue.completeIf("read", first, true, "value received"));
        assertEquals("read-second", queue.currentLabel());
        assertEquals(1, listener.failures.size());
        assertTrue(listener.failures.get(0).startsWith("read-first: timed out"));

        assertTrue(queue.completeIf("read", second, true, "value received"));
        assertFalse(queue.isBusy());
    }

    @Test
    public void callbackOfADifferentKindIsRejected() {
        UUID uuid = UUID.randomUUID();
        queue.enqueue(task("read", uuid, "read-a"));

        assertFalse(queue.completeIf("write", uuid, true, "value written"));
        assertTrue(queue.isBusy());
        assertTrue(queue.completeIf("read", uuid, true, "value received"));
    }

    @Test
    public void nullUuidMatchesOnlyItsOwnKind() {
        queue.enqueue(task("mtu", null, "request mtu 517"));

        assertTrue(queue.inFlight("mtu", null));
        assertFalse(queue.completeIf("discover", null, true, "services discovered"));
        assertTrue(queue.completeIf("mtu", null, true, "MTU 517"));
    }

    @Test
    public void startFailureIsReportedAndTheQueueContinues() {
        queue.enqueue(new GattOperationQueue.Task("read", UUID.randomUUID(), "read-broken", new Runnable() {
            @Override
            public void run() {
                throw new IllegalStateException("radio busy");
            }
        }));
        queue.enqueue(task("read", UUID.randomUUID(), "read-next"));

        assertEquals(1, listener.failures.size());
        assertTrue(listener.failures.get(0).contains("read-broken: start failed: radio busy"));
        assertEquals("read-next", queue.currentLabel());
    }

    @Test
    public void clearDropsRunningAndQueuedOperations() {
        queue.enqueue(task("read", UUID.randomUUID(), "read-a"));
        queue.enqueue(task("read", UUID.randomUUID(), "read-b"));

        queue.clear();

        assertFalse(queue.isBusy());
        assertEquals(0, queue.pendingCount());
        assertEquals(0, scheduler.size());
        assertFalse(queue.complete(true, "late"));
        assertEquals(Arrays.asList("read-a"), started);
        assertNull(queue.currentLabel());
    }

    @Test
    public void abortDropsQueuedWorkBeforeFailingSoNothingStartsOnAClosingConnection() {
        queue.enqueue(task("read", UUID.randomUUID(), "read-a"));
        queue.enqueue(task("read", UUID.randomUUID(), "read-b"));
        queue.enqueue(task("write", UUID.randomUUID(), "write-c"));

        assertTrue(queue.abort("connection closed"));

        assertEquals(Arrays.asList("read-a"), started);
        assertEquals(0, queue.pendingCount());
        assertFalse(queue.isBusy());
        assertEquals(0, scheduler.size());
        assertEquals(1, listener.failures.size());
        assertTrue(listener.failures.get(0).startsWith("read-a: connection closed"));
        assertFalse(queue.complete(true, "late callback"));
        assertEquals(Arrays.asList("read-a"), started);
    }

    private static final class FakeScheduler implements GattOperationQueue.Scheduler {
        final List<Runnable> tasks = new ArrayList<>();
        final List<Long> delays = new ArrayList<>();

        @Override
        public void schedule(Runnable task, long delayMs) {
            tasks.add(task);
            delays.add(delayMs);
        }

        @Override
        public void cancel(Runnable task) {
            tasks.remove(task);
        }

        void fire() {
            List<Runnable> copy = new ArrayList<>(tasks);
            tasks.clear();
            for (Runnable task : copy) {
                task.run();
            }
        }

        int size() {
            return tasks.size();
        }
    }

    private static final class RecordingListener implements GattOperationQueue.Listener {
        final List<String> logs = new ArrayList<>();
        final List<String> failures = new ArrayList<>();

        @Override
        public void onLog(String message) {
            logs.add(message);
        }

        @Override
        public void onFailed(String label, String detail) {
            failures.add(label + ": " + detail);
        }
    }
}
