package io.github.jopojp.uplink.core.history;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The history database ({@code <world>/uplink/history.db}, SQLite in WAL mode, ADR 0008/0014).
 *
 * <ul>
 *   <li>All writes run on one writer thread, in order, each in its own transaction. {@link
 *       #submit} never blocks: when the bounded queue is full the write is dropped and counted, so
 *       the server thread is never slowed down.
 *   <li>Reads use a separate connection; WAL lets them run while the writer writes.
 *   <li>Schema migrations run once, in order, each in a transaction. A database written by a newer
 *       Uplink is left untouched.
 *   <li>Any failure (missing driver or native library, broken file, repeated write errors such as a
 *       full disk) disables the history only; the server and the rest of Uplink keep running.
 * </ul>
 */
public final class HistoryDatabase implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(HistoryDatabase.class);
    public static final int DEFAULT_QUEUE_CAPACITY = 4096;
    /** After this many failed writes in a row the history is disabled (no endless retries). */
    public static final int MAX_CONSECUTIVE_FAILURES = 5;

    /** One schema step; {@code version} counts up from 1. */
    public record Migration(int version, String... statements) {
        public Migration {
            if (version < 1) {
                throw new IllegalArgumentException("migration versions start at 1");
            }
            statements = statements.clone();
        }
    }

    /**
     * @param reason why the history is disabled; empty when enabled
     * @param queued writes waiting for the writer thread
     * @param droppedWrites writes dropped because the queue was full or the history was disabled
     */
    public record Status(boolean enabled, String reason, int schemaVersion, int queued, long droppedWrites) {}

    @FunctionalInterface
    public interface Write {
        void apply(Connection connection) throws Exception;
    }

    @FunctionalInterface
    public interface Read<T> {
        T apply(Connection connection) throws Exception;
    }

    private static final Write STOP = connection -> {};

    private final Path file;
    private final BlockingQueue<Write> queue;
    private final AtomicLong dropped = new AtomicLong();
    private final Object readLock = new Object();
    private final Connection writeConnection;
    private final Connection readConnection;
    private final Thread writer;
    private final int schemaVersion;
    private volatile String disabledReason;
    private volatile boolean closed;
    private int consecutiveFailures;

    private HistoryDatabase(
            Path file,
            Connection writeConnection,
            Connection readConnection,
            int schemaVersion,
            int capacity,
            String disabledReason) {
        this.file = file;
        this.writeConnection = writeConnection;
        this.readConnection = readConnection;
        this.schemaVersion = schemaVersion;
        this.queue = new ArrayBlockingQueue<>(Math.max(1, capacity));
        this.disabledReason = disabledReason;
        if (disabledReason == null) {
            this.writer = new Thread(this::runWriter, "Uplink history writer");
            this.writer.setDaemon(true);
            this.writer.start();
        } else {
            this.writer = null;
        }
    }

    public static HistoryDatabase open(Path file, List<Migration> migrations) {
        return open(file, migrations, DEFAULT_QUEUE_CAPACITY);
    }

    /** Opens and migrates the database; never throws: a failure returns a disabled database. */
    public static HistoryDatabase open(Path file, List<Migration> migrations, int queueCapacity) {
        Connection write = null;
        Connection read = null;
        try {
            Class.forName("org.sqlite.JDBC");
            Files.createDirectories(file.toAbsolutePath().getParent());
            String url = "jdbc:sqlite:" + file.toAbsolutePath();
            write = DriverManager.getConnection(url);
            try (Statement statement = write.createStatement()) {
                statement.execute("PRAGMA busy_timeout = 5000");
                statement.execute("PRAGMA journal_mode = WAL");
                statement.execute("PRAGMA synchronous = NORMAL");
                statement.execute("PRAGMA foreign_keys = ON");
            }
            int version = migrate(write, migrations);
            read = DriverManager.getConnection(url);
            try (Statement statement = read.createStatement()) {
                statement.execute("PRAGMA busy_timeout = 5000");
                statement.execute("PRAGMA query_only = ON");
            }
            return new HistoryDatabase(file, write, read, version, queueCapacity, null);
        } catch (Exception | LinkageError e) {
            closeQuietly(write);
            closeQuietly(read);
            String reason =
                    e instanceof NewerSchemaException ? e.getMessage() : "cannot open " + file.getFileName() + ": " + e;
            LOGGER.warn("History disabled: {}", reason);
            return new HistoryDatabase(file, null, null, 0, 0, reason);
        }
    }

    /**
     * Queues a write for the writer thread. Never blocks.
     *
     * @return false if the write was dropped (queue full, history disabled or closed)
     */
    public boolean submit(Write write) {
        Objects.requireNonNull(write, "write");
        if (disabledReason != null || closed || !queue.offer(write)) {
            dropped.incrementAndGet();
            return false;
        }
        return true;
    }

    /** Runs a query on the read connection. */
    public <T> T read(Read<T> read) throws Exception {
        if (disabledReason != null || closed) {
            throw new IllegalStateException("history is not available: " + status().reason());
        }
        synchronized (readLock) {
            return read.apply(readConnection);
        }
    }

    /**
     * Copies the database to {@code target} with SQLite's online backup, on the calling thread and
     * its own connection: a consistent snapshot while the writer keeps writing (WAL). Call it off
     * the server thread; it takes as long as copying the file.
     */
    public void backupTo(Path target) throws Exception {
        if (disabledReason != null || closed) {
            throw new IllegalStateException("history is not available: " + status().reason());
        }
        String path = target.toAbsolutePath().toString();
        if (path.contains("\"")) {
            throw new IllegalArgumentException("backup path must not contain quotes: " + path);
        }
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
                Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = 5000");
            // sqlite-jdbc's extension command for sqlite3_backup_*.
            statement.executeUpdate("backup to \"" + path + "\"");
        }
    }

    /** Waits until everything queued so far is written. */
    public boolean flush(Duration timeout) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        if (!submit(connection -> done.countDown())) {
            return false;
        }
        return done.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    public Status status() {
        String reason = disabledReason;
        return new Status(reason == null, reason == null ? "" : reason, schemaVersion, queue.size(), dropped.get());
    }

    /** Writes what is queued (up to 10 s), then closes the connections. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        if (writer != null) {
            try {
                queue.put(STOP);
                writer.join(TimeUnit.SECONDS.toMillis(10));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (writer.isAlive()) {
                LOGGER.warn("History writer did not finish within 10 s; {} writes are lost", queue.size());
                writer.interrupt();
            }
        }
        synchronized (readLock) {
            closeQuietly(readConnection);
        }
        closeQuietly(writeConnection);
    }

    private void runWriter() {
        while (true) {
            Write write;
            try {
                write = queue.take();
            } catch (InterruptedException e) {
                return;
            }
            if (write == STOP) {
                return;
            }
            if (disabledReason != null) {
                continue;
            }
            try {
                writeConnection.setAutoCommit(false);
                write.apply(writeConnection);
                writeConnection.commit();
                consecutiveFailures = 0;
            } catch (Exception e) {
                rollbackQuietly();
                consecutiveFailures++;
                if (consecutiveFailures == 1) {
                    LOGGER.warn("History write failed: {}", e.toString());
                }
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    disabledReason = "write failed " + consecutiveFailures + " times in a row: " + e;
                    LOGGER.error("History disabled: {}", disabledReason);
                    dropped.addAndGet(queue.size());
                    queue.removeIf(queued -> queued != STOP);
                }
            } finally {
                try {
                    writeConnection.setAutoCommit(true);
                } catch (SQLException e) {
                    // The next write reports a broken connection.
                }
            }
        }
    }

    private static int migrate(Connection connection, List<Migration> migrations) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS schema_version (version INTEGER NOT NULL)");
        }
        int stored = 0;
        try (Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT max(version) FROM schema_version")) {
            if (rows.next()) {
                stored = rows.getInt(1);
            }
        }
        int current = stored;
        int known = migrations.stream().mapToInt(Migration::version).max().orElse(0);
        if (current > known) {
            throw new NewerSchemaException("history database schema " + current
                    + " is newer than this Uplink supports (" + known + "); left untouched");
        }
        List<Migration> pending = migrations.stream()
                .filter(migration -> migration.version() > current)
                .sorted(Comparator.comparingInt(Migration::version))
                .toList();
        for (Migration migration : pending) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                for (String sql : migration.statements()) {
                    statement.execute(sql);
                }
                try (PreparedStatement insert =
                        connection.prepareStatement("INSERT INTO schema_version (version) VALUES (?)")) {
                    insert.setInt(1, migration.version());
                    insert.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
        return Math.max(current, known);
    }

    private void rollbackQuietly() {
        try {
            writeConnection.rollback();
        } catch (SQLException e) {
            // Nothing to roll back or the connection is gone; the failure is already counted.
        }
    }

    private static void closeQuietly(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException e) {
            LOGGER.debug("Closing a history connection failed", e);
        }
    }

    private static final class NewerSchemaException extends SQLException {
        NewerSchemaException(String message) {
            super(message);
        }
    }
}
