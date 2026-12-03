package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Principal;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * One open event stream. Exactly one writer task drains its bounded queue; before every write it
 * re-checks authorization under the same lock, so nothing is sent after access was revoked.
 */
final class SseConnection {
    static final int MAX_QUEUED_EVENTS = 16;

    private final EventSink sink;
    private final BooleanSupplier stillAuthorized;
    private final Principal principal;
    private final Runnable onClose;
    private final LongSupplier nanoClock;
    private final Deque<byte[]> queue = new ArrayDeque<>();
    private final Object writeLock = new Object();
    private boolean draining;
    private volatile boolean closed;
    private volatile long writeStartedNanos;

    SseConnection(
            EventSink sink,
            BooleanSupplier stillAuthorized,
            Principal principal,
            Runnable onClose,
            LongSupplier nanoClock) {
        this.sink = sink;
        this.stillAuthorized = stillAuthorized;
        this.principal = principal;
        this.onClose = onClose;
        this.nanoClock = nanoClock;
    }

    Principal principal() {
        return principal;
    }

    boolean isClosed() {
        return closed;
    }

    /** Queues an event; when the queue is full the oldest event is dropped (live data). */
    void offer(byte[] event, Executor writers) {
        synchronized (queue) {
            if (closed) {
                return;
            }
            if (queue.size() >= MAX_QUEUED_EVENTS) {
                queue.removeFirst();
            }
            queue.addLast(event);
            if (draining) {
                return;
            }
            draining = true;
        }
        try {
            writers.execute(this::drain);
        } catch (RejectedExecutionException e) {
            close();
        }
    }

    /** Closes the connection now if access was revoked. */
    void recheck() {
        if (closed) {
            return;
        }
        synchronized (writeLock) {
            if (!closed && !stillAuthorized.getAsBoolean()) {
                close();
            }
        }
    }

    /** Whether a write has been blocked for longer than {@code timeoutNanos}. */
    boolean writeStalled(long timeoutNanos) {
        long started = writeStartedNanos;
        return started != 0 && nanoClock.getAsLong() - started > timeoutNanos;
    }

    void close() {
        synchronized (queue) {
            if (closed) {
                return;
            }
            closed = true;
            queue.clear();
        }
        sink.close();
        onClose.run();
    }

    private void drain() {
        while (true) {
            byte[] next;
            synchronized (queue) {
                next = queue.pollFirst();
                if (next == null || closed) {
                    draining = false;
                    return;
                }
            }
            synchronized (writeLock) {
                if (closed) {
                    return;
                }
                if (!stillAuthorized.getAsBoolean()) {
                    close();
                    return;
                }
                writeStartedNanos = Math.max(1, nanoClock.getAsLong());
                try {
                    sink.write(next);
                } catch (IOException | RuntimeException e) {
                    close();
                    return;
                } finally {
                    writeStartedNanos = 0;
                }
            }
        }
    }
}
