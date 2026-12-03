package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Principal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Open event streams and the events sent to them (see {@code api/sse.md}).
 *
 * <ul>
 *   <li>At most {@link #MAX_CONNECTIONS} streams, {@link #MAX_PER_PLAYER} per player.
 *   <li>New streams first get {@code retry} and the latest value of every event.
 *   <li>Once per second every stream is re-authorized and streams whose write is stuck for longer
 *       than {@link #WRITE_TIMEOUT} are closed.
 *   <li>Writes run on a small dedicated pool, never on HTTP workers or the server thread.
 * </ul>
 */
public final class EventHub implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(EventHub.class);
    public static final int MAX_CONNECTIONS = 64;
    public static final int MAX_PER_PLAYER = 4;
    public static final Duration WRITE_TIMEOUT = Duration.ofSeconds(10);
    static final int RETRY_MILLIS = 5000;

    private final Set<SseConnection> connections = ConcurrentHashMap.newKeySet();
    private final Map<String, byte[]> latest = new LinkedHashMap<>();
    private final ExecutorService writers;
    private final ScheduledExecutorService scheduler;
    private final LongSupplier nanoClock;
    private final Duration writeTimeout;
    private volatile boolean closed;

    public EventHub() {
        this(daemonPool("Uplink SSE", 4), daemonScheduler(), System::nanoTime, WRITE_TIMEOUT);
    }

    EventHub(
            ExecutorService writers,
            ScheduledExecutorService scheduler,
            LongSupplier nanoClock,
            Duration writeTimeout) {
        this.writers = Objects.requireNonNull(writers, "writers");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.writeTimeout = Objects.requireNonNull(writeTimeout, "writeTimeout");
        scheduler.scheduleAtFixedRate(this::maintain, 1, 1, TimeUnit.SECONDS);
    }

    /** Runs {@code task} on the hub's scheduler, e.g. to publish live values. */
    public void every(Duration interval, Runnable task) {
        scheduler.scheduleAtFixedRate(
                () -> {
                    try {
                        task.run();
                    } catch (RuntimeException e) {
                        LOGGER.error("Event publisher failed", e);
                    }
                },
                0,
                interval.toMillis(),
                TimeUnit.MILLISECONDS);
    }

    /** Whether another stream for this player would stay within the limits. */
    public boolean hasRoomFor(Principal principal) {
        return !closed && connections.size() < MAX_CONNECTIONS && countFor(principal) < MAX_PER_PLAYER;
    }

    /** The body of an event stream response for {@code principal}. */
    public Consumer<EventSink> stream(Principal principal, BooleanSupplier stillAuthorized) {
        return sink -> {
            SseConnection[] self = new SseConnection[1];
            self[0] = new SseConnection(sink, stillAuthorized, principal, () -> connections.remove(self[0]), nanoClock);
            open(self[0]);
        };
    }

    private void open(SseConnection connection) {
        // Limits are checked again here; the route checked them before answering 200.
        if (closed || connections.size() >= MAX_CONNECTIONS || countFor(connection.principal()) >= MAX_PER_PLAYER) {
            connection.close();
            return;
        }
        connections.add(connection);
        connection.offer(("retry: " + RETRY_MILLIS + "\n\n").getBytes(StandardCharsets.UTF_8), writers);
        synchronized (latest) {
            latest.values().forEach(event -> connection.offer(event, writers));
        }
    }

    /** Sends an event to every open stream and keeps it as the latest value for new streams. */
    public void publish(String event, String json) {
        byte[] bytes = ("event: " + event + "\ndata: " + json + "\n\n").getBytes(StandardCharsets.UTF_8);
        synchronized (latest) {
            latest.put(event, bytes);
        }
        for (SseConnection connection : connections) {
            connection.offer(bytes, writers);
        }
    }

    public int connectionCount() {
        return connections.size();
    }

    /** Closes all streams and stops the hub's threads. */
    @Override
    public void close() {
        closed = true;
        connections.forEach(SseConnection::close);
        connections.clear();
        scheduler.shutdownNow();
        writers.shutdownNow();
    }

    private void maintain() {
        long timeout = writeTimeout.toNanos();
        for (SseConnection connection : connections) {
            if (connection.writeStalled(timeout)) {
                connection.close();
            } else {
                connection.recheck();
            }
            if (connection.isClosed()) {
                connections.remove(connection);
            }
        }
    }

    private long countFor(Principal principal) {
        return connections.stream()
                .filter(connection -> connection.principal().equals(principal))
                .count();
    }

    static ExecutorService daemonPool(String name, int threads) {
        AtomicInteger counter = new AtomicInteger();
        return Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, name + " " + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    static ScheduledExecutorService daemonScheduler() {
        return Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "Uplink events");
            thread.setDaemon(true);
            return thread;
        });
    }
}
