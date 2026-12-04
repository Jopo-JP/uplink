package io.github.jopojp.uplink.core.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.metrics.GaugeAggregate;
import io.github.jopojp.uplink.core.metrics.Metrics;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HistoryBackupsTest {
    private static final HistoryRecorder.SeriesKey TPS = new HistoryRecorder.SeriesKey(Metrics.TPS, Map.of());

    @TempDir
    Path dir;

    private Instant now = Instant.parse("2026-12-04T10:00:00Z");

    private HistoryBackups backups(HistoryDatabase database) {
        return new HistoryBackups(database, dir.resolve("backups"), 2, Clock.fixed(now, ZoneOffset.UTC));
    }

    private static long samples(Path file) throws Exception {
        try (HistoryDatabase copy = HistoryDatabase.open(file, HistorySchema.MIGRATIONS)) {
            assertTrue(copy.status().enabled(), copy.status().reason());
            return copy.read(connection -> {
                try (PreparedStatement check = connection.prepareStatement("PRAGMA integrity_check");
                        ResultSet rows = check.executeQuery()) {
                    rows.next();
                    assertEquals("ok", rows.getString(1));
                }
                try (PreparedStatement query =
                                connection.prepareStatement("SELECT count(*) FROM samples WHERE tier = 0");
                        ResultSet rows = query.executeQuery()) {
                    rows.next();
                    return rows.getLong(1);
                }
            });
        }
    }

    @Test
    void copiesTheDatabaseWhileItIsWritten() throws Exception {
        try (HistoryDatabase database = HistoryDatabase.open(dir.resolve("history.db"), HistorySchema.MIGRATIONS)) {
            HistoryRecorder recorder = HistoryRecorder.start(database, Tier.DEFAULTS, now, "test");
            for (int i = 0; i < 100; i++) {
                recorder.recordSecond(now.plusSeconds(i), Map.of(TPS, GaugeAggregate.EMPTY.add(20)));
            }
            assertTrue(database.flush(Duration.ofSeconds(10)));

            Path backup = backups(database).create().get(30, TimeUnit.SECONDS);
            for (int i = 100; i < 200; i++) { // keeps writing after the copy
                recorder.recordSecond(now.plusSeconds(i), Map.of(TPS, GaugeAggregate.EMPTY.add(20)));
            }
            assertTrue(database.flush(Duration.ofSeconds(10)));

            assertEquals(dir.resolve("backups").resolve("history-20261204-100000.db"), backup);
            assertEquals(100, samples(backup), "the backup holds the state when it was taken");
            try (Stream<Path> files = Files.list(dir.resolve("backups"))) {
                assertEquals(List.of(backup), files.toList(), "no temporary files are left");
            }
        }
    }

    @Test
    void keepsOnlyTheNewestBackups() throws Exception {
        try (HistoryDatabase database = HistoryDatabase.open(dir.resolve("history.db"), HistorySchema.MIGRATIONS)) {
            for (int i = 0; i < 3; i++) {
                now = now.plusSeconds(60);
                backups(database).create().get(30, TimeUnit.SECONDS);
            }
            try (Stream<Path> files = Files.list(dir.resolve("backups"))) {
                assertEquals(
                        List.of("history-20261204-100200.db", "history-20261204-100300.db"),
                        files.map(path -> path.getFileName().toString())
                                .sorted()
                                .toList());
            }
        }
    }

    @Test
    void aDisabledHistoryCannotBeBackedUp() throws Exception {
        // A directory where the database file should be: opening fails, the history is disabled.
        HistoryDatabase disabled =
                HistoryDatabase.open(Files.createDirectories(dir.resolve("history.db")), HistorySchema.MIGRATIONS);
        assertFalse(disabled.status().enabled());
        ExecutionException failure = assertThrows(
                ExecutionException.class, () -> backups(disabled).create().get(30, TimeUnit.SECONDS));
        assertTrue(
                failure.getCause() instanceof IllegalStateException,
                failure.getCause().toString());
    }
}
