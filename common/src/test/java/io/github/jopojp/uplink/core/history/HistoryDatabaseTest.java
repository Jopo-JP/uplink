package io.github.jopojp.uplink.core.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HistoryDatabaseTest {
    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("uplink").resolve("history.db");
    }

    private static final List<HistoryDatabase.Migration> MIGRATIONS = List.of(
            new HistoryDatabase.Migration(1, "CREATE TABLE things (id INTEGER PRIMARY KEY, name TEXT NOT NULL)"),
            new HistoryDatabase.Migration(2, "ALTER TABLE things ADD COLUMN size INTEGER NOT NULL DEFAULT 0"));

    private static int count(HistoryDatabase db) throws Exception {
        return db.read(connection -> {
            try (Statement statement = connection.createStatement();
                    ResultSet rows = statement.executeQuery("SELECT count(*) FROM things")) {
                rows.next();
                return rows.getInt(1);
            }
        });
    }

    @Test
    void createsAndMigratesANewDatabase() throws Exception {
        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS)) {
            HistoryDatabase.Status status = db.status();

            assertTrue(status.enabled(), status.toString());
            assertEquals(2, status.schemaVersion());
            assertEquals(0, count(db));
        }
        assertTrue(Files.exists(file()));
    }

    @Test
    void writesRunInOrderOnTheWriterThreadAndSurviveReopening() throws Exception {
        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS)) {
            for (int i = 0; i < 100; i++) {
                int id = i;
                assertTrue(db.submit(connection -> {
                    try (Statement statement = connection.createStatement()) {
                        statement.execute("INSERT INTO things (id, name) VALUES (" + id + ", 'thing " + id + "')");
                    }
                    assertTrue(Thread.currentThread().getName().startsWith("Uplink history"));
                }));
            }
        }
        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS)) {
            assertEquals(100, count(db), "close drains the queue");
            assertEquals(2, db.status().schemaVersion());
        }
    }

    @Test
    void aFullQueueDropsWritesInsteadOfBlocking() throws Exception {
        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS, 4)) {
            CountDownLatch release = new CountDownLatch(1);
            db.submit(connection -> release.await(5, TimeUnit.SECONDS));
            int accepted = 0;
            long start = System.nanoTime();
            for (int i = 0; i < 50; i++) {
                if (db.submit(connection -> {})) {
                    accepted++;
                }
            }
            assertTrue(Duration.ofNanos(System.nanoTime() - start).toMillis() < 1000, "submit never blocks");
            release.countDown();

            assertTrue(accepted <= 5, "accepted " + accepted);
            assertTrue(db.status().droppedWrites() >= 45, db.status().toString());
        }
    }

    @Test
    void aDatabaseFromANewerUplinkIsLeftAlone() throws Exception {
        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS)) {
            assertTrue(db.status().enabled());
        }
        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS.subList(0, 1))) {
            HistoryDatabase.Status status = db.status();

            assertFalse(status.enabled());
            assertTrue(status.reason().contains("newer"), status.reason());
            assertFalse(db.submit(connection -> {}));
        }
    }

    @Test
    void aBrokenFileDisablesHistoryOnly() throws IOException {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "this is not a database, just some text that is long enough to matter");

        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS)) {
            assertFalse(db.status().enabled());
            assertFalse(db.status().reason().isBlank());
            assertFalse(db.submit(connection -> {}));
        }
    }

    @Test
    void repeatedWriteFailuresDisableHistory() throws Exception {
        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS)) {
            for (int i = 0; i < HistoryDatabase.MAX_CONSECUTIVE_FAILURES + 2; i++) {
                db.submit(connection -> {
                    try (Statement statement = connection.createStatement()) {
                        statement.execute("INSERT INTO missing_table VALUES (1)");
                    }
                });
            }
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (db.status().enabled() && System.nanoTime() < deadline) {
                Thread.sleep(10);
            }

            assertFalse(db.status().enabled(), db.status().toString());
            assertTrue(db.status().reason().contains("write"), db.status().reason());
        }
    }

    @Test
    void aSucceedingWriteResetsTheFailureCount() throws Exception {
        try (HistoryDatabase db = HistoryDatabase.open(file(), MIGRATIONS)) {
            for (int round = 0; round < 3; round++) {
                for (int i = 0; i < HistoryDatabase.MAX_CONSECUTIVE_FAILURES - 1; i++) {
                    db.submit(connection -> {
                        try (Statement statement = connection.createStatement()) {
                            statement.execute("INSERT INTO missing_table VALUES (1)");
                        }
                    });
                }
                int id = round;
                db.submit(connection -> {
                    try (Statement statement = connection.createStatement()) {
                        statement.execute("INSERT INTO things (id, name) VALUES (" + id + ", 'ok')");
                    }
                });
            }
            assertTrue(db.flush(Duration.ofSeconds(5)));
            assertEquals(3, count(db));
            assertTrue(db.status().enabled());
        }
    }
}
