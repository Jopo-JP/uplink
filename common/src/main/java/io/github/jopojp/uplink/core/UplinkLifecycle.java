package io.github.jopojp.uplink.core;

import java.util.Objects;

/**
 * Tracks whether Uplink is active on the current logical server.
 *
 * <p>Loader glue forwards server start and stop events here. A start while already running and a
 * stop while not running are ignored, so duplicate or out-of-order loader events cannot start
 * Uplink twice. After a stop, the next integrated world can start it again.
 */
public final class UplinkLifecycle {
    /** Receives the effective start and stop transitions. */
    public interface Listener {
        void onStart(ServerKind kind);

        void onStop();
    }

    private final Listener listener;
    private boolean running;

    public UplinkLifecycle(Listener listener) {
        this.listener = Objects.requireNonNull(listener, "listener");
    }

    public synchronized void serverStarting(ServerKind kind) {
        Objects.requireNonNull(kind, "kind");
        if (running) {
            return;
        }
        running = true;
        listener.onStart(kind);
    }

    public synchronized void serverStopped() {
        if (!running) {
            return;
        }
        running = false;
        listener.onStop();
    }

    public synchronized boolean isRunning() {
        return running;
    }
}
