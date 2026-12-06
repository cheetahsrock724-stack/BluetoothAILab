package com.bluetoothailab;

import java.util.ArrayDeque;
import java.util.UUID;

/**
 * Serialized GATT operation queue.
 *
 * <p>At most one operation is in flight; each operation gets a timeout; and a callback only
 * completes the operation whose kind and characteristic UUID it matches, so a late result from
 * a timed-out operation cannot complete a later one. Deliberately free of Android types so the
 * state machine can be unit tested on the JVM; the host supplies the scheduler and the listener.
 */
public final class GattOperationQueue {

    /** Runs work later. The app posts to a main-thread Handler; tests drive it by hand. */
    public interface Scheduler {
        void schedule(Runnable task, long delayMs);

        void cancel(Runnable task);
    }

    /** Receives progress for the activity log and failures the user should see. */
    public interface Listener {
        void onLog(String message);

        void onFailed(String label, String detail);
    }

    /** One queued request: what it is, which characteristic it addresses, and how to start it. */
    public static final class Task {
        public final String kind;
        public final UUID uuid;
        public final String label;
        public final Runnable start;

        public Task(String kind, UUID uuid, String label, Runnable start) {
            this.kind = kind;
            this.uuid = uuid;
            this.label = label;
            this.start = start;
        }
    }

    private final ArrayDeque<Task> pending = new ArrayDeque<>();
    private final Scheduler scheduler;
    private final Listener listener;
    private final long timeoutMs;
    private Task current;
    private Runnable timeoutTask;
    private int token;

    public GattOperationQueue(long timeoutMs, Scheduler scheduler, Listener listener) {
        this.timeoutMs = timeoutMs;
        this.scheduler = scheduler;
        this.listener = listener;
    }

    public boolean isBusy() {
        return current != null;
    }

    public int pendingCount() {
        return pending.size();
    }

    public String currentLabel() {
        return current == null ? null : current.label;
    }

    /** Queues a task and starts it immediately when nothing else is in flight. */
    public void enqueue(Task task) {
        if (current != null) {
            listener.onLog(task.label + " queued behind " + current.label + ".");
        }
        pending.add(task);
        pump();
    }

    /** Starts the next task if none is running. */
    public void pump() {
        if (current != null || pending.isEmpty()) {
            return;
        }
        final Task task = pending.poll();
        current = task;
        final int scheduled = ++token;
        timeoutTask = () -> onTimeout(scheduled);
        scheduler.schedule(timeoutTask, timeoutMs);
        listener.onLog(task.label + " started.");
        try {
            task.start.run();
        } catch (RuntimeException e) {
            complete(false, "start failed: " + e.getMessage());
        }
    }

    /** Called by the scheduler; ignores tokens from operations that already finished. */
    public void onTimeout(int scheduledToken) {
        if (current == null || scheduledToken != token) {
            return;
        }
        complete(false, "timed out after " + (timeoutMs / 1000) + "s");
    }

    /** True when the running task has this kind and, when given, this characteristic UUID. */
    public boolean inFlight(String kind, UUID uuid) {
        return current != null && current.kind.equals(kind) && (uuid == null || uuid.equals(current.uuid));
    }

    /** Completes whatever is running. Returns false when nothing was running. */
    public boolean complete(boolean ok, String detail) {
        if (current == null) {
            return false;
        }
        Task task = current;
        current = null;
        token++;
        cancelTimeout();
        listener.onLog(task.label + (ok ? " complete: " : " failed: ") + detail);
        if (!ok) {
            listener.onFailed(task.label, detail);
        }
        pump();
        return true;
    }

    /** Completes the running task only if it matches kind and UUID; stale callbacks are rejected. */
    public boolean completeIf(String kind, UUID uuid, boolean ok, String detail) {
        if (!inFlight(kind, uuid)) {
            return false;
        }
        return complete(ok, detail);
    }

    /**
     * Drops queued work, then fails the running task. Because the queue is emptied first, nothing new
     * starts afterwards - used when the connection is closing and a queued operation must not run.
     */
    public boolean abort(String reason) {
        pending.clear();
        return complete(false, reason);
    }

    /** Drops the running task and everything queued. */
    public void clear() {
        pending.clear();
        current = null;
        token++;
        cancelTimeout();
    }

    private void cancelTimeout() {
        if (timeoutTask != null) {
            scheduler.cancel(timeoutTask);
            timeoutTask = null;
        }
    }
}
