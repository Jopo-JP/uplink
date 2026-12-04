package io.github.jopojp.uplink.core.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.metrics.Aggregate;
import io.github.jopojp.uplink.core.metrics.GaugeAggregate;
import io.github.jopojp.uplink.core.metrics.HistogramAggregate;
import io.github.jopojp.uplink.core.metrics.Metrics;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HistoryRecorderTest {
    /** Small tiers so the test stays fast: 1 s kept 60 s, 60 s forever. */
    private static final List<Tier> TIERS = List.of(new Tier(0, 1, 60), new Tier(1, 60, 0));

    private static final HistoryRecorder.SeriesKey TPS = new HistoryRecorder.SeriesKey(Metrics.TPS, Map.of());
    private static final HistoryRecorder.SeriesKey OVERWORLD_TICK =
            new HistoryRecorder.SeriesKey(Metrics.DIMENSION_TICK_MS, Map.of("dimension", "minecraft:overworld"));

    @TempDir
    Path dir;

    private Instant time = Instant.parse("2026-12-04T10:00:00Z");

    private HistoryDatabase open() {
        return HistoryDatabase.open(dir.resolve("history.db"), HistorySchema.MIGRATIONS);
    }

    private void seconds(HistoryRecorder recorder, int count, double tps) {
        for (int i = 0; i < count; i++) {
            Map<HistoryRecorder.SeriesKey, Aggregate> samples = Map.of(
                    TPS, GaugeAggregate.EMPTY.add(tps),
                    OVERWORLD_TICK,
                            HistogramAggregate.empty(Metrics.TICK_MS_V1).add(5).add(12));
            recorder.recordSecond(time, samples);
            time = time.plusSeconds(1);
        }
    }

    private static int rows(HistoryDatabase db, int tier) throws Exception {
        return db.read(connection -> {
            try (PreparedStatement query = connection.prepareStatement("SELECT count(*) FROM samples WHERE tier = ?")) {
                query.setInt(1, tier);
                try (ResultSet result = query.executeQuery()) {
                    result.next();
                    return result.getInt(1);
                }
            }
        });
    }

    private static List<HistoryRecorder.Point> points(HistoryDatabase db, HistoryRecorder.SeriesKey key, int tier)
            throws Exception {
        return HistoryRecorder.query(db, key, tier, 0, Long.MAX_VALUE);
    }

    @Test
    void recordsEverySecondAndAggregatesCoarserTiers() throws Exception {
        try (HistoryDatabase db = open()) {
            HistoryRecorder recorder = HistoryRecorder.start(db, TIERS, time, "test");
            seconds(recorder, 130, 20.0);
            recorder.close(time);
            assertTrue(db.flush(Duration.ofSeconds(10)));

            assertEquals(130, recorder.runtime());
            List<HistoryRecorder.Point> minutes = points(db, TPS, 1);
            assertEquals(
                    List.of(0L, 60L, 120L),
                    minutes.stream().map(HistoryRecorder.Point::runtime).toList());
            assertEquals(60, ((GaugeAggregate) minutes.get(0).aggregate()).count());
            assertEquals(10, ((GaugeAggregate) minutes.get(2).aggregate()).count(), "partial bucket written on close");
            HistogramAggregate tickMinute =
                    (HistogramAggregate) points(db, OVERWORLD_TICK, 1).get(0).aggregate();
            assertEquals(120, tickMinute.count());
        }
    }

    @Test
    void oldFineSamplesArePrunedByRuntime() throws Exception {
        try (HistoryDatabase db = open()) {
            HistoryRecorder recorder = HistoryRecorder.start(db, TIERS, time, "test");
            seconds(recorder, 130, 20.0);
            recorder.close(time);
            assertTrue(db.flush(Duration.ofSeconds(10)));

            // Tier 0 keeps 60 s per series (2 series), tier 1 keeps everything.
            assertEquals(2 * 60, rows(db, 0));
            assertEquals(2 * 3, rows(db, 1));
        }
    }

    @Test
    void runtimeContinuesAcrossRestartsAndPartialBucketsMerge() throws Exception {
        try (HistoryDatabase db = open()) {
            HistoryRecorder recorder = HistoryRecorder.start(db, TIERS, time, "test");
            seconds(recorder, 90, 20.0);
            recorder.close(time);
        }
        time = time.plus(Duration.ofDays(7)); // the server was off for a week
        try (HistoryDatabase db = open()) {
            HistoryRecorder recorder = HistoryRecorder.start(db, TIERS, time, "test");
            assertEquals(90, recorder.runtime(), "the runtime axis continues where it stopped");
            seconds(recorder, 20, 10.0);
            recorder.close(time);
            assertTrue(db.flush(Duration.ofSeconds(10)));

            List<HistoryRecorder.Point> minutes = points(db, TPS, 1);
            assertEquals(
                    List.of(0L, 60L),
                    minutes.stream().map(HistoryRecorder.Point::runtime).toList());
            GaugeAggregate second = (GaugeAggregate) minutes.get(1).aggregate();
            assertEquals(50, second.count(), "30 s before and 20 s after the restart");
            assertEquals(10.0, second.min());
            assertEquals(2, HistoryRecorder.sessions(db), "one session per start");
            assertEquals(
                    110, points(db, TPS, 0).get(points(db, TPS, 0).size() - 1).runtime() + 1);
        }
    }
}
