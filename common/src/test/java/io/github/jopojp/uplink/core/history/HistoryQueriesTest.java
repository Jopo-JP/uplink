package io.github.jopojp.uplink.core.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.metrics.Aggregate;
import io.github.jopojp.uplink.core.metrics.GaugeAggregate;
import io.github.jopojp.uplink.core.metrics.HistogramAggregate;
import io.github.jopojp.uplink.core.metrics.Metrics;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HistoryQueriesTest {
    private static final List<Tier> TIERS = List.of(new Tier(0, 1, 600), new Tier(1, 60, 0));
    private static final HistoryRecorder.SeriesKey TPS = new HistoryRecorder.SeriesKey(Metrics.TPS, Map.of());
    private static final HistoryRecorder.SeriesKey OVERWORLD =
            new HistoryRecorder.SeriesKey(Metrics.DIMENSION_TICK_MS, Map.of("dimension", "minecraft:overworld"));

    @TempDir
    Path dir;

    private HistoryDatabase database;
    private HistoryRecorder recorder;
    private HistoryQueries queries;

    @BeforeEach
    void record() throws Exception {
        database = HistoryDatabase.open(dir.resolve("history.db"), HistorySchema.MIGRATIONS);
        Instant time = Instant.parse("2026-12-04T10:00:00Z");
        recorder = HistoryRecorder.start(database, TIERS, time, "test");
        for (int i = 0; i < 300; i++) {
            Map<HistoryRecorder.SeriesKey, Aggregate> samples = Map.of(
                    TPS, GaugeAggregate.EMPTY.add(i % 2 == 0 ? 20 : 18),
                    OVERWORLD,
                            HistogramAggregate.empty(Metrics.TICK_MS_V1).add(4).add(40));
            recorder.recordSecond(time.plusSeconds(i), samples);
        }
        assertTrue(database.flush(Duration.ofSeconds(10)));
        queries = new HistoryQueries(database, TIERS, recorder::runtime);
    }

    @AfterEach
    void close() {
        database.close();
    }

    @Test
    void listsRecordedSeries() throws Exception {
        HistoryQueries.SeriesList list = queries.series();

        assertEquals(300, list.runtimeSeconds());
        assertEquals(List.of(OVERWORLD, TPS), list.series());
    }

    @Test
    void choosesTheFinestResolutionThatCoversTheRange() throws Exception {
        // Default: the last hour, clipped to the 300 s recorded so far, in seconds.
        HistoryQueries.Result recent = queries.query(TPS, null, null, null);
        assertEquals(1, recent.tier().seconds());
        assertEquals(0, recent.from());
        assertEquals(300, recent.to());
        assertEquals(300, recent.points().size());

        HistoryQueries.Result coarse = queries.query(TPS, 0L, 300L, "1m");
        assertEquals(
                List.of(0L, 60L, 120L, 180L, 240L),
                coarse.points().stream().map(HistoryRecorder.Point::runtime).toList());
        assertEquals(19.0, ((GaugeAggregate) coarse.points().get(0).aggregate()).mean(), 1e-9);
    }

    @Test
    void autoSkipsResolutionsWhoseRetentionDoesNotReachBack() throws Exception {
        // 1 s keeps 600 s: a range starting before runtime - 600 needs minutes.
        assertEquals(1, queries.query(TPS, 0L, 1000L, null).tier().seconds(), "still kept in seconds");
        assertEquals(60, queries.query(TPS, 0L, 2000L, null).tier().seconds(), "too many points in seconds");
        HistoryQueries longRun = new HistoryQueries(database, TIERS, () -> 5000);
        assertEquals(60, longRun.query(TPS, 0L, 5000L, null).tier().seconds());
    }

    @Test
    void rejectsInvalidRequests() throws Exception {
        assertThrows(HistoryQueries.InvalidQueryException.class, () -> queries.query(TPS, 10L, 5L, null));
        assertThrows(HistoryQueries.InvalidQueryException.class, () -> queries.query(TPS, 0L, 10L, "5m"));
        assertThrows(HistoryQueries.InvalidQueryException.class, () -> queries.query(TPS, 0L, 100_000L, "1s"));
        assertThrows(HistoryQueries.InvalidQueryException.class, () -> HistoryQueries.key("nope", Map.of()));
        assertThrows(
                HistoryQueries.InvalidQueryException.class, () -> HistoryQueries.key("dimension.tick_ms", Map.of()));
        assertEquals(OVERWORLD, HistoryQueries.key("dimension.tick_ms", Map.of("dimension", "minecraft:overworld")));
    }

    @Test
    void autoSkipsResolutionsThatWereThinnedOut() throws Exception {
        // Simulate thinning: the first 120 s of tier 0 are gone, the minutes are complete.
        assertTrue(database.submit(connection -> {
            try (var delete = connection.prepareStatement("DELETE FROM samples WHERE tier = 0 AND runtime < 120")) {
                delete.executeUpdate();
            }
        }));
        assertTrue(database.flush(Duration.ofSeconds(10)));

        assertEquals(60, queries.query(TPS, 0L, 300L, null).tier().seconds(), "seconds no longer reach back to 0");
        assertEquals(1, queries.query(TPS, 120L, 300L, null).tier().seconds());
    }

    @Test
    void aSeriesThatStartedLaterKeepsAFineResolution() throws Exception {
        HistoryRecorder.SeriesKey nether =
                new HistoryRecorder.SeriesKey(Metrics.DIMENSION_TICK_MS, Map.of("dimension", "minecraft:the_nether"));
        for (int i = 0; i < 30; i++) {
            recorder.recordSecond(
                    Instant.parse("2026-12-04T11:00:00Z").plusSeconds(i),
                    Map.of(nether, HistogramAggregate.empty(Metrics.TICK_MS_V1).add(2)));
        }
        assertTrue(database.flush(Duration.ofSeconds(10)));

        HistoryQueries.Result result = queries.query(nether, 0L, 330L, null);
        assertEquals(1, result.tier().seconds(), "no data before 300 is not missing data");
        assertEquals(30, result.points().size());
    }
}
