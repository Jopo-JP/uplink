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

class HistoryBudgetTest {
    /** Seconds and minutes, both kept forever: only the budget limits them. */
    private static final List<Tier> TIERS = List.of(new Tier(0, 1, 0), new Tier(1, 60, 0));

    private static final long BUDGET = 128 * 1024;
    private static final HistoryRecorder.SeriesKey TPS = new HistoryRecorder.SeriesKey(Metrics.TPS, Map.of());
    private static final HistoryRecorder.SeriesKey MSPT = new HistoryRecorder.SeriesKey(Metrics.MSPT, Map.of());

    @TempDir
    Path dir;

    private static HistoryRecorder record(HistoryDatabase database, long budget, int seconds) {
        Instant time = Instant.parse("2026-12-04T10:00:00Z");
        HistoryRecorder recorder = HistoryRecorder.start(database, TIERS, time, "test", budget);
        for (int i = 0; i < seconds; i++) {
            Map<HistoryRecorder.SeriesKey, Aggregate> samples = Map.of(
                    TPS, GaugeAggregate.EMPTY.add(19.5 + (i % 7) / 10.0),
                    MSPT,
                            HistogramAggregate.empty(Metrics.TICK_MS_V1)
                                    .add(i % 40)
                                    .add(3));
            recorder.recordSecond(time.plusSeconds(i), samples);
        }
        recorder.close(time.plusSeconds(seconds));
        return recorder;
    }

    private static long count(HistoryDatabase database, String sql) throws Exception {
        return database.read(connection -> {
            try (PreparedStatement query = connection.prepareStatement(sql);
                    ResultSet rows = query.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        });
    }

    @Test
    void thinsTheFinestTierFirstAndKeepsCoarseAggregates() throws Exception {
        try (HistoryDatabase database = HistoryDatabase.open(dir.resolve("history.db"), HistorySchema.MIGRATIONS)) {
            HistoryRecorder recorder = record(database, BUDGET, 3000);
            assertTrue(database.flush(Duration.ofSeconds(10)));

            HistoryRecorder.Storage storage = recorder.storage();
            assertTrue(storage.usedBytes() <= BUDGET, "used " + storage.usedBytes());
            assertTrue(storage.thinnedRows() > 0);
            assertEquals(BUDGET, storage.budgetBytes());
            assertTrue(count(database, "SELECT min(runtime) FROM samples WHERE tier = 0") > 0, "oldest seconds gone");
            assertEquals(2 * 50, count(database, "SELECT count(*) FROM samples WHERE tier = 1"), "all minutes kept");
            assertTrue(count(database, "SELECT count(*) FROM thinning WHERE tier = 0") > 0, "thinning recorded");
            assertEquals(0, count(database, "SELECT count(*) FROM thinning WHERE tier = 1"));
        }
    }

    @Test
    void withoutBudgetNothingIsThinned() throws Exception {
        try (HistoryDatabase database = HistoryDatabase.open(dir.resolve("history.db"), HistorySchema.MIGRATIONS)) {
            HistoryRecorder recorder = record(database, 0, 3000);
            assertTrue(database.flush(Duration.ofSeconds(10)));

            assertTrue(recorder.storage().usedBytes() > BUDGET, "the test data exceeds the budget");
            assertEquals(0, recorder.storage().thinnedRows());
            assertEquals(2 * 3000, count(database, "SELECT count(*) FROM samples WHERE tier = 0"));
        }
    }
}
