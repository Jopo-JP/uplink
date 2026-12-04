package io.github.jopojp.uplink.core.history;

import java.util.List;

/**
 * The history database schema. Append migrations; never change one that was released. Series and
 * aggregates join in later versions (#27, #28).
 */
public final class HistorySchema {
    public static final List<HistoryDatabase.Migration> MIGRATIONS = List.of(new HistoryDatabase.Migration(
            1, "CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID"));

    private HistorySchema() {}
}
