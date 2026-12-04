package io.github.jopojp.uplink.core.history;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the history within its storage budget (plan §6, #29). Runs on the writer thread.
 *
 * <ul>
 *   <li>Size is the space in use: database pages minus free pages (freed pages are reused, the
 *       file itself does not shrink).
 *   <li>At {@value #WARN_PERCENT} % of the budget a warning is logged once per server start.
 *   <li>Over the budget, the oldest buckets of the finest tier that still has data are deleted in
 *       steps of a quarter of its range until the size is at {@value #TARGET_PERCENT} %. The
 *       coarsest tier is never thinned. Each step is recorded in the {@code thinning} table.
 *   <li>At most {@value #MAX_STEPS} steps per check: no unbounded work. A failing delete (e.g. a
 *       full disk) counts as a failed write and eventually disables the history.
 * </ul>
 */
final class HistoryBudget {
    private static final Logger LOGGER = LoggerFactory.getLogger(HistoryBudget.class);
    static final int WARN_PERCENT = 80;
    static final int TARGET_PERCENT = 90;
    static final int MAX_STEPS = 20;

    /** Size in use and rows deleted by thinning in this check. */
    record Outcome(long usedBytes, long thinnedRows) {}

    private final long budgetBytes;
    private boolean warned;
    private boolean thinningLogged;
    private boolean coarseOverLogged;

    /** @param budgetBytes 0 for no limit */
    HistoryBudget(long budgetBytes) {
        this.budgetBytes = budgetBytes;
    }

    long budgetBytes() {
        return budgetBytes;
    }

    Outcome enforce(Connection connection, List<Tier> tiers, long runtime, Instant time) throws SQLException {
        long used = usedBytes(connection);
        if (budgetBytes <= 0) {
            return new Outcome(used, 0);
        }
        if (!warned && used >= budgetBytes / 100 * WARN_PERCENT) {
            warned = true;
            LOGGER.warn(
                    "History uses {} MiB of its {} MiB budget; the finest resolutions are thinned out when it is full",
                    mebibytes(used),
                    mebibytes(budgetBytes));
        }
        long thinned = 0;
        long target = budgetBytes / 100 * TARGET_PERCENT;
        int steps = 0;
        while (used > budgetBytes || (thinned > 0 && used > target)) {
            if (steps++ >= MAX_STEPS) {
                break;
            }
            long deleted = thinOnce(connection, tiers, runtime, time);
            if (deleted == 0) {
                if (!coarseOverLogged) {
                    coarseOverLogged = true;
                    LOGGER.warn("History is over its budget with only the coarsest resolution left; raise"
                            + " history.maxSizeMb");
                }
                break;
            }
            thinned += deleted;
            used = usedBytes(connection);
        }
        if (thinned > 0 && !thinningLogged) {
            thinningLogged = true;
            LOGGER.warn(
                    "History reached its {} MiB budget; thinned out the oldest fine buckets", mebibytes(budgetBytes));
        }
        return new Outcome(used, thinned);
    }

    /** Deletes the oldest quarter of the finest non-empty tier; returns the rows deleted. */
    private static long thinOnce(Connection connection, List<Tier> tiers, long runtime, Instant time)
            throws SQLException {
        for (Tier tier : tiers.subList(0, tiers.size() - 1)) {
            long oldest;
            long newest;
            try (PreparedStatement range =
                    connection.prepareStatement("SELECT min(runtime), max(runtime) FROM samples WHERE tier = ?")) {
                range.setInt(1, tier.id());
                try (ResultSet rows = range.executeQuery()) {
                    rows.next();
                    if (rows.getObject(1) == null) {
                        continue;
                    }
                    oldest = rows.getLong(1);
                    newest = rows.getLong(2);
                }
            }
            long cut = oldest + Math.max(tier.seconds(), (newest - oldest + 1) / 4);
            int deleted;
            try (PreparedStatement delete =
                    connection.prepareStatement("DELETE FROM samples WHERE tier = ? AND runtime < ?")) {
                delete.setInt(1, tier.id());
                delete.setLong(2, cut);
                deleted = delete.executeUpdate();
            }
            try (PreparedStatement record = connection.prepareStatement(
                    "INSERT INTO thinning (time, runtime, tier, before_runtime, rows) VALUES (?, ?, ?, ?, ?)")) {
                record.setLong(1, time.getEpochSecond());
                record.setLong(2, runtime);
                record.setInt(3, tier.id());
                record.setLong(4, cut);
                record.setLong(5, deleted);
                record.executeUpdate();
            }
            return deleted;
        }
        return 0;
    }

    static long usedBytes(Connection connection) throws SQLException {
        long pages = pragma(connection, "page_count") - pragma(connection, "freelist_count");
        return pages * pragma(connection, "page_size");
    }

    private static long pragma(Connection connection, String name) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement("PRAGMA " + name);
                ResultSet rows = query.executeQuery()) {
            return rows.next() ? rows.getLong(1) : 0;
        }
    }

    private static long mebibytes(long bytes) {
        return Math.round(bytes / (1024.0 * 1024.0));
    }
}
