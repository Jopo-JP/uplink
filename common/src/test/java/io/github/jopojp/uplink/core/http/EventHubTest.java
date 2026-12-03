package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.auth.Principal;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class EventHubTest {
    private static final Principal ALEX = new Principal(UUID.randomUUID(), "Alex");

    /** Records writes; can block writes until closed. */
    static final class FakeSink implements EventSink {
        final List<String> written = new CopyOnWriteArrayList<>();
        final CountDownLatch closed = new CountDownLatch(1);
        volatile CountDownLatch blockWrites;

        @Override
        public void write(byte[] bytes) throws IOException {
            CountDownLatch block = blockWrites;
            if (block != null) {
                try {
                    if (!closed.await(30, TimeUnit.SECONDS)) {
                        throw new IOException("test timeout");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                throw new IOException("closed");
            }
            written.add(new String(bytes, StandardCharsets.UTF_8));
        }

        @Override
        public void close() {
            closed.countDown();
        }

        String all() {
            return String.join("", written);
        }
    }

    private final EventHub hub = new EventHub(
            EventHub.daemonPool("test SSE", 2), EventHub.daemonScheduler(), System::nanoTime, Duration.ofMillis(200));

    @AfterEach
    void close() {
        hub.close();
    }

    private static void eventually(java.util.function.BooleanSupplier condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < deadline, message);
            Thread.sleep(10);
        }
    }

    @Test
    void newStreamsGetRetryAndTheLatestValues() throws Exception {
        hub.publish("server.tick", "{\"n\":1}");
        hub.publish("server.tick", "{\"n\":2}");
        FakeSink sink = new FakeSink();

        hub.stream(ALEX, () -> true).accept(sink);
        hub.publish("server.tick", "{\"n\":3}");

        eventually(() -> sink.written.size() == 3, "3 writes: " + sink.written);
        assertEquals(
                "retry: 5000\n\nevent: server.tick\ndata: {\"n\":2}\n\nevent: server.tick\ndata: {\"n\":3}\n\n",
                sink.all());
    }

    @Test
    void revokedStreamsGetNothingMoreAndAreClosed() throws Exception {
        AtomicBoolean authorized = new AtomicBoolean(true);
        FakeSink sink = new FakeSink();
        hub.stream(ALEX, authorized::get).accept(sink);
        hub.publish("server.tick", "{}");
        eventually(() -> sink.written.size() == 2, "retry and first event");

        authorized.set(false);
        hub.publish("server.tick", "{}");

        assertTrue(sink.closed.await(5, TimeUnit.SECONDS));
        assertEquals(2, sink.written.size());
        eventually(() -> hub.connectionCount() == 0, "connection removed");
    }

    @Test
    void revocationClosesIdleStreamsWithinASecond() throws Exception {
        AtomicBoolean authorized = new AtomicBoolean(true);
        FakeSink sink = new FakeSink();
        hub.stream(ALEX, authorized::get).accept(sink);

        authorized.set(false);

        assertTrue(sink.closed.await(3, TimeUnit.SECONDS));
    }

    @Test
    void stuckWritesCloseTheStream() throws Exception {
        FakeSink sink = new FakeSink();
        sink.blockWrites = new CountDownLatch(1);

        hub.stream(ALEX, () -> true).accept(sink);

        assertTrue(sink.closed.await(3, TimeUnit.SECONDS), "watchdog closes a write blocked past the timeout");
        eventually(() -> hub.connectionCount() == 0, "connection removed");
    }

    @Test
    void limitsStreamsPerPlayer() {
        for (int i = 0; i < EventHub.MAX_PER_PLAYER; i++) {
            assertTrue(hub.hasRoomFor(ALEX));
            hub.stream(ALEX, () -> true).accept(new FakeSink());
        }

        assertFalse(hub.hasRoomFor(ALEX));
        assertTrue(hub.hasRoomFor(new Principal(UUID.randomUUID(), "Steve")));
        FakeSink extra = new FakeSink();
        hub.stream(ALEX, () -> true).accept(extra);
        assertEquals(0, extra.closed.getCount(), "a stream over the limit is closed at once");
    }

    @Test
    void slowClientsOnlyKeepTheNewestEvents() {
        FakeSink sink = new FakeSink();
        SseConnection connection = new SseConnection(sink, () -> true, ALEX, () -> {}, System::nanoTime);
        List<Runnable> scheduled = new CopyOnWriteArrayList<>();
        int total = SseConnection.MAX_QUEUED_EVENTS + 5;

        for (int i = 0; i < total; i++) {
            connection.offer(("e" + i).getBytes(StandardCharsets.UTF_8), scheduled::add);
        }
        assertEquals(1, scheduled.size(), "exactly one writer task per connection");
        scheduled.get(0).run();

        assertEquals(SseConnection.MAX_QUEUED_EVENTS, sink.written.size());
        assertEquals("e5", sink.written.get(0), "the oldest events were dropped");
        assertEquals("e" + (total - 1), sink.written.get(sink.written.size() - 1));
    }
}
