package io.github.jopojp.uplink.core.history;

import io.github.jopojp.uplink.core.metrics.JvmStats;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Samples once per second on its own thread and records into the history until closed. */
public final class HistoryRecording implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(HistoryRecording.class);

    private final HistoryDatabase database;
    private final HistoryRecorder recorder;
    private final ScheduledExecutorService scheduler;
    private final Clock clock;
    private boolean failureLogged;

    private HistoryRecording(HistoryDatabase database, HistoryRecorder recorder, HistorySampler sampler, Clock clock) {
        this.database = database;
        this.recorder = recorder;
        this.clock = clock;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "Uplink history sampler");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleAtFixedRate(() -> sample(sampler), 0, 1, TimeUnit.SECONDS);
    }

    public static HistoryRecording start(
            HistoryDatabase database,
            List<Tier> tiers,
            String version,
            long budgetBytes,
            TickStats ticks,
            Supplier<Map<String, TickStats>> dimensions,
            Supplier<WorldSnapshot> world,
            Supplier<Map<HistoryRecorder.SeriesKey, Double>> integrationGauges,
            Clock clock) {
        HistoryRecorder recorder = HistoryRecorder.start(database, tiers, clock.instant(), version, budgetBytes);
        HistorySampler sampler = new HistorySampler(
                ticks,
                dimensions,
                world,
                JvmStats::snapshot,
                integrationGauges,
                recorder::recordSecond,
                System::nanoTime);
        return new HistoryRecording(database, recorder, sampler, clock);
    }

    public HistoryDatabase database() {
        return database;
    }

    public HistoryRecorder recorder() {
        return recorder;
    }

    private void sample(HistorySampler sampler) {
        try {
            sampler.sample(clock.instant());
        } catch (RuntimeException e) {
            // Keep sampling; a broken second must not stop the recording.
            if (!failureLogged) {
                failureLogged = true;
                LOGGER.warn("History sampling failed: {}", e.toString());
            }
        }
    }

    /** Stops sampling and writes the partial buckets; close the database afterwards. */
    @Override
    public void close() {
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        recorder.close(clock.instant());
    }
}
