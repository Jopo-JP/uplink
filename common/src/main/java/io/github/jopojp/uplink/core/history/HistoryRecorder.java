package io.github.jopojp.uplink.core.history;

import io.github.jopojp.uplink.core.metrics.Aggregate;
import io.github.jopojp.uplink.core.metrics.BucketSchema;
import io.github.jopojp.uplink.core.metrics.MetricDefinition;
import io.github.jopojp.uplink.core.metrics.Metrics;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes one aggregate per series and active second into the history and rolls them up into the
 * coarser tiers (plan §6, #28).
 *
 * <ul>
 *   <li>The time axis is <em>active runtime</em>: seconds the server actually ran. Pauses and
 *       downtime do not advance it, so retention never eats data while the server is off. Each row
 *       also stores its UTC time and session.
 *   <li>Tier 0 is written every second, in the same transaction as the persisted runtime, so a
 *       crash never rewinds the axis.
 *   <li>The coarser tiers are merged from an in-memory bucket of the first coarse tier (1 min by
 *       default): when it completes, it is merged into the matching bucket of every coarse tier.
 *       A partial bucket is merged on {@link #close}; after a crash at most that bucket is missing
 *       from the coarse tiers (tier 0 still has its seconds).
 *   <li>Retention prunes by runtime once per coarse bucket and on close; then the storage budget
 *       is enforced ({@link HistoryBudget}).
 * </ul>
 *
 * <p>Call {@link #recordSecond} and {@link #close} from one thread. Database work runs on the
 * writer thread of {@link HistoryDatabase}; nothing here blocks on I/O except {@link #start}.
 */
public final class HistoryRecorder {
    private static final Logger LOGGER = LoggerFactory.getLogger(HistoryRecorder.class);
    static final String RUNTIME_KEY = "runtime";
    /** Bucket schemas by version, to decode stored histograms. */
    static final Map<Integer, BucketSchema> SCHEMAS = Map.of(Metrics.TICK_MS_V1.version(), Metrics.TICK_MS_V1);

    /** A series: a metric and its label values. */
    public record SeriesKey(MetricDefinition metric, Map<String, String> labels) {
        public SeriesKey {
            Objects.requireNonNull(metric, "metric");
            labels = metric.labels(labels);
        }

        /** Canonical label text: sorted, URL-encoded {@code key=value} pairs joined by {@code &}. */
        String labelText() {
            return new TreeMap<>(labels)
                    .entrySet().stream()
                            .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                            .collect(Collectors.joining("&"));
        }

        private static String encode(String text) {
            return URLEncoder.encode(text, StandardCharsets.UTF_8);
        }
    }

    /**
     * Storage as of the last budget check (once per minute and on close).
     *
     * @param budgetBytes 0 for no limit
     * @param thinnedRows buckets deleted to stay within the budget since the server started
     */
    public record Storage(long usedBytes, long budgetBytes, long thinnedRows) {}

    /** One stored bucket. */
    public record Point(long runtime, Instant time, long session, Aggregate aggregate) {}

    private final HistoryDatabase database;
    private final List<Tier> tiers;
    private final long session;
    private final HistoryBudget budget;
    private volatile Storage storage;
    /** Writer thread only. */
    private final Map<SeriesKey, Long> seriesIds = new HashMap<>();

    /** Written by the recording thread only; volatile for status readers. */
    private volatile long runtime;

    private Map<SeriesKey, Aggregate> bucket = new HashMap<>();
    private long bucketStart;
    private Instant bucketTime;
    private boolean closed;

    private HistoryRecorder(HistoryDatabase database, List<Tier> tiers, long session, long runtime, long budgetBytes) {
        this.database = database;
        this.budget = new HistoryBudget(budgetBytes);
        this.storage = new Storage(0, budgetBytes, 0);
        this.tiers = tiers;
        this.session = session;
        this.runtime = runtime;
        this.bucketStart = runtime;
    }

    /**
     * Reads the stored runtime and registers a new session. Runs a short read on the calling
     * thread; call it while the server starts, not from the tick thread.
     *
     * @param tiers tier 0 first; every coarser tier's bucket is a multiple of tier 1's
     */
    public static HistoryRecorder start(HistoryDatabase database, List<Tier> tiers, Instant now, String version) {
        return start(database, tiers, now, version, 0);
    }

    /** @param budgetBytes storage budget, 0 for no limit ({@link HistoryBudget}) */
    public static HistoryRecorder start(
            HistoryDatabase database, List<Tier> tiers, Instant now, String version, long budgetBytes) {
        validate(tiers);
        long runtime = 0;
        long session = 1;
        if (database.status().enabled()) {
            try {
                long[] stored = database.read(connection -> new long[] {
                    longQuery(connection, "SELECT value FROM meta WHERE key = '" + RUNTIME_KEY + "'"),
                    longQuery(connection, "SELECT max(id) FROM sessions")
                });
                runtime = stored[0];
                session = stored[1] + 1;
            } catch (Exception e) {
                LOGGER.warn("Cannot read the history runtime; starting at 0: {}", e.toString());
            }
            long id = session;
            long startedRuntime = runtime;
            database.submit(connection -> {
                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO sessions (id, started_at, started_runtime, version) VALUES (?, ?, ?, ?)")) {
                    insert.setLong(1, id);
                    insert.setLong(2, now.getEpochSecond());
                    insert.setLong(3, startedRuntime);
                    insert.setString(4, version);
                    insert.executeUpdate();
                }
            });
        }
        return new HistoryRecorder(database, List.copyOf(tiers), session, runtime, budgetBytes);
    }

    private static void validate(List<Tier> tiers) {
        if (tiers.size() < 2 || tiers.get(0).seconds() != 1) {
            throw new IllegalArgumentException("need a 1 s tier 0 and at least one coarser tier");
        }
        long base = tiers.get(1).seconds();
        for (int i = 0; i < tiers.size(); i++) {
            Tier tier = tiers.get(i);
            if (tier.id() != i) {
                throw new IllegalArgumentException("tier ids must count up from 0");
            }
            if (i >= 1 && tier.seconds() % base != 0) {
                throw new IllegalArgumentException("tier " + i + " is not a multiple of tier 1");
            }
        }
    }

    /** Seconds of active runtime recorded so far, across all sessions. */
    public long runtime() {
        return runtime;
    }

    public long session() {
        return session;
    }

    public Storage storage() {
        return storage;
    }

    /** Records one active second. Never blocks; writes are dropped if the queue is full. */
    public void recordSecond(Instant time, Map<SeriesKey, Aggregate> samples) {
        if (closed) {
            return;
        }
        long second = runtime;
        Map<SeriesKey, Aggregate> copy = Map.copyOf(samples);
        runtime++;
        long persisted = runtime;
        write(connection -> {
            for (Map.Entry<SeriesKey, Aggregate> sample : copy.entrySet()) {
                replace(connection, seriesId(connection, sample.getKey(), second), 0, second, time, sample.getValue());
            }
            storeRuntime(connection, persisted);
        });

        if (bucket.isEmpty()) {
            bucketStart = second - second % tiers.get(1).seconds();
            bucketTime = time;
        }
        copy.forEach((key, aggregate) -> bucket.merge(key, aggregate, Aggregate::mergeWith));
        if (runtime % tiers.get(1).seconds() == 0) {
            flushBucket(time);
        }
    }

    /** Merges the partial bucket, prunes and stores the runtime. Later calls do nothing. */
    public void close(Instant time) {
        if (closed) {
            return;
        }
        flushBucket(time);
        long persisted = runtime;
        database.submit(connection -> {
            storeRuntime(connection, persisted);
            try (PreparedStatement update =
                    connection.prepareStatement("UPDATE sessions SET stopped_at = ? WHERE id = ?")) {
                update.setLong(1, time.getEpochSecond());
                update.setLong(2, session);
                update.executeUpdate();
            }
        });
        closed = true;
    }

    /** @param now time of the latest sample, for the thinning record */
    private void flushBucket(Instant now) {
        if (bucket.isEmpty()) {
            prune(now);
            return;
        }
        Map<SeriesKey, Aggregate> done = bucket;
        long start = bucketStart;
        Instant time = bucketTime;
        bucket = new HashMap<>();
        write(connection -> {
            for (Map.Entry<SeriesKey, Aggregate> entry : done.entrySet()) {
                long series = seriesId(connection, entry.getKey(), start);
                for (Tier tier : tiers.subList(1, tiers.size())) {
                    merge(connection, series, tier.id(), start - start % tier.seconds(), time, entry.getValue());
                }
            }
        });
        prune(now);
    }

    private void prune(Instant time) {
        long now = runtime;
        database.submit(connection -> {
            for (Tier tier : tiers) {
                if (tier.retentionSeconds() == 0) {
                    continue;
                }
                try (PreparedStatement delete =
                        connection.prepareStatement("DELETE FROM samples WHERE tier = ? AND runtime < ?")) {
                    delete.setInt(1, tier.id());
                    delete.setLong(2, now - tier.retentionSeconds());
                    delete.executeUpdate();
                }
            }
            HistoryBudget.Outcome outcome = budget.enforce(connection, tiers, now, time);
            Storage previous = storage;
            storage = new Storage(
                    outcome.usedBytes(), budget.budgetBytes(), previous.thinnedRows() + outcome.thinnedRows());
        });
    }

    /** Submits a write that resolves series ids; a failed write forgets ids it may have cached. */
    private void write(HistoryDatabase.Write write) {
        database.submit(connection -> {
            try {
                write.apply(connection);
            } catch (Exception e) {
                seriesIds.clear();
                throw e;
            }
        });
    }

    /** @param runtime the second being written, stored as the series' first if it is new */
    private long seriesId(Connection connection, SeriesKey key, long runtime) throws SQLException {
        Long cached = seriesIds.get(key);
        if (cached != null) {
            return cached;
        }
        String labels = key.labelText();
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT OR IGNORE INTO series (name, labels, first_runtime) VALUES (?, ?, ?)")) {
            insert.setString(1, key.metric().name());
            insert.setString(2, labels);
            insert.setLong(3, runtime);
            insert.executeUpdate();
        }
        long id = findSeries(connection, key.metric().name(), labels);
        // Cached before the commit; write() clears the cache if the transaction rolls back.
        seriesIds.put(key, id);
        return id;
    }

    private static long findSeries(Connection connection, String name, String labels) throws SQLException {
        try (PreparedStatement query =
                connection.prepareStatement("SELECT id FROM series WHERE name = ? AND labels = ?")) {
            query.setString(1, name);
            query.setString(2, labels);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? rows.getLong(1) : -1;
            }
        }
    }

    private void replace(Connection connection, long series, int tier, long bucket, Instant time, Aggregate value)
            throws SQLException {
        try (PreparedStatement upsert = connection.prepareStatement(
                "INSERT OR REPLACE INTO samples (series, tier, runtime, time, session, data) VALUES (?, ?, ?, ?, ?, ?)")) {
            upsert.setLong(1, series);
            upsert.setInt(2, tier);
            upsert.setLong(3, bucket);
            upsert.setLong(4, time.getEpochSecond());
            upsert.setLong(5, session);
            upsert.setString(6, AggregateCodec.encode(value));
            upsert.executeUpdate();
        }
    }

    /** Merges into an existing bucket (written before a restart) or inserts a new one. */
    private void merge(Connection connection, long series, int tier, long bucket, Instant time, Aggregate value)
            throws SQLException {
        try (PreparedStatement query =
                connection.prepareStatement("SELECT data FROM samples WHERE series = ? AND tier = ? AND runtime = ?")) {
            query.setLong(1, series);
            query.setInt(2, tier);
            query.setLong(3, bucket);
            try (ResultSet rows = query.executeQuery()) {
                if (rows.next()) {
                    Aggregate merged =
                            AggregateCodec.decode(rows.getString(1), SCHEMAS).mergeWith(value);
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE samples SET data = ? WHERE series = ? AND tier = ? AND runtime = ?")) {
                        update.setString(1, AggregateCodec.encode(merged));
                        update.setLong(2, series);
                        update.setInt(3, tier);
                        update.setLong(4, bucket);
                        update.executeUpdate();
                    }
                    return;
                }
            }
        }
        replace(connection, series, tier, bucket, time, value);
    }

    private static void storeRuntime(Connection connection, long runtime) throws SQLException {
        try (PreparedStatement upsert =
                connection.prepareStatement("INSERT OR REPLACE INTO meta (key, value) VALUES (?, ?)")) {
            upsert.setString(1, RUNTIME_KEY);
            upsert.setString(2, Long.toString(runtime));
            upsert.executeUpdate();
        }
    }

    private static long longQuery(Connection connection, String sql) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(sql);
                ResultSet rows = query.executeQuery()) {
            return rows.next() ? Long.parseLong(Objects.requireNonNullElse(rows.getString(1), "0")) : 0;
        }
    }

    /** Buckets of one series and tier with {@code from <= runtime < to}, oldest first. */
    public static List<Point> query(HistoryDatabase database, SeriesKey key, int tier, long from, long to)
            throws Exception {
        return database.read(connection -> {
            long series = findSeries(connection, key.metric().name(), key.labelText());
            List<Point> points = new ArrayList<>();
            if (series < 0) {
                return points;
            }
            try (PreparedStatement query =
                    connection.prepareStatement("SELECT runtime, time, session, data FROM samples"
                            + " WHERE series = ? AND tier = ? AND runtime >= ? AND runtime < ? ORDER BY runtime")) {
                query.setLong(1, series);
                query.setInt(2, tier);
                query.setLong(3, from);
                query.setLong(4, to);
                try (ResultSet rows = query.executeQuery()) {
                    while (rows.next()) {
                        points.add(new Point(
                                rows.getLong(1),
                                Instant.ofEpochSecond(rows.getLong(2)),
                                rows.getLong(3),
                                AggregateCodec.decode(rows.getString(4), SCHEMAS)));
                    }
                }
            }
            return points;
        });
    }

    /**
     * How far a series reaches back in a tier.
     *
     * @param first the series' first recorded second (0 if unknown)
     * @param oldest start of the oldest stored bucket in the tier, null if there is none
     */
    record Coverage(long first, Long oldest) {}

    /** Null if the series was never recorded. */
    static Coverage coverage(HistoryDatabase database, SeriesKey key, int tier) throws Exception {
        return database.read(connection -> {
            long first;
            long series;
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT id, coalesce(first_runtime, 0) FROM series WHERE name = ? AND labels = ?")) {
                query.setString(1, key.metric().name());
                query.setString(2, key.labelText());
                try (ResultSet rows = query.executeQuery()) {
                    if (!rows.next()) {
                        return null;
                    }
                    series = rows.getLong(1);
                    first = rows.getLong(2);
                }
            }
            try (PreparedStatement query =
                    connection.prepareStatement("SELECT min(runtime) FROM samples WHERE series = ? AND tier = ?")) {
                query.setLong(1, series);
                query.setInt(2, tier);
                try (ResultSet rows = query.executeQuery()) {
                    Long oldest = rows.next() && rows.getObject(1) != null ? rows.getLong(1) : null;
                    return new Coverage(first, oldest);
                }
            }
        });
    }

    /** Number of recorded server starts. */
    public static int sessions(HistoryDatabase database) throws Exception {
        return database.read(connection -> (int) longQuery(connection, "SELECT count(*) FROM sessions"));
    }
}
