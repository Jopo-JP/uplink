package io.github.jopojp.uplink.core.history;

import java.util.List;

/**
 * The history database schema. Append migrations; never change one that was released.
 *
 * <ul>
 *   <li>{@code sessions}: one row per server start.
 *   <li>{@code series}: one row per metric name and label set; {@code first_runtime} is its first
 *       recorded second (null for series from before schema 3).
 *   <li>{@code samples}: one aggregate per series, tier and bucket. {@code runtime} is the bucket
 *       start in seconds of active runtime (pauses and downtime do not count); {@code time} the
 *       UTC epoch second of the bucket's first sample; {@code data} the {@link AggregateCodec} text.
 *   <li>{@code thinning}: buckets of {@code tier} before {@code before_runtime} deleted to stay
 *       within the storage budget ({@link HistoryBudget}).
 * </ul>
 */
public final class HistorySchema {
    public static final List<HistoryDatabase.Migration> MIGRATIONS = List.of(
            new HistoryDatabase.Migration(
                    1, "CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID"),
            new HistoryDatabase.Migration(
                    2,
                    "CREATE TABLE sessions (id INTEGER PRIMARY KEY, started_at INTEGER NOT NULL,"
                            + " started_runtime INTEGER NOT NULL, version TEXT NOT NULL, stopped_at INTEGER)",
                    "CREATE TABLE series (id INTEGER PRIMARY KEY, name TEXT NOT NULL, labels TEXT NOT NULL,"
                            + " UNIQUE (name, labels))",
                    "CREATE TABLE samples (series INTEGER NOT NULL REFERENCES series (id), tier INTEGER NOT NULL,"
                            + " runtime INTEGER NOT NULL, time INTEGER NOT NULL, session INTEGER NOT NULL,"
                            + " data TEXT NOT NULL, PRIMARY KEY (series, tier, runtime)) WITHOUT ROWID",
                    "CREATE INDEX samples_by_age ON samples (tier, runtime)"),
            new HistoryDatabase.Migration(
                    3,
                    "CREATE TABLE thinning (time INTEGER NOT NULL, runtime INTEGER NOT NULL, tier INTEGER NOT NULL,"
                            + " before_runtime INTEGER NOT NULL, rows INTEGER NOT NULL)",
                    "ALTER TABLE series ADD COLUMN first_runtime INTEGER"));

    private HistorySchema() {}
}
