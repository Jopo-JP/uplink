package io.github.jopojp.uplink.core.history;

import io.github.jopojp.uplink.core.metrics.MetricDefinition;
import io.github.jopojp.uplink.core.metrics.Metrics;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongSupplier;

/** Reads the history for the API. Runs on the caller's thread (HTTP), never on the tick thread. */
public final class HistoryQueries {
    /** Points chosen automatically at most; a smaller range gets a finer resolution. */
    public static final int AUTO_MAX_POINTS = 1500;
    /** Points per request at most. */
    public static final int MAX_POINTS = 5000;
    /** Range when {@code from} is missing: the last hour of active runtime. */
    public static final long DEFAULT_RANGE_SECONDS = 3600;

    /** A request the client has to fix (HTTP 400). */
    public static final class InvalidQueryException extends Exception {
        public InvalidQueryException(String message) {
            super(message);
        }
    }

    public record SeriesList(long runtimeSeconds, List<HistoryRecorder.SeriesKey> series) {}

    /** {@code from}/{@code to} are the effective range; points start at the bucket containing {@code from}. */
    public record Result(Tier tier, long from, long to, long runtimeSeconds, List<HistoryRecorder.Point> points) {}

    private final HistoryDatabase database;
    private final List<Tier> tiers;
    private final LongSupplier runtime;

    public HistoryQueries(HistoryDatabase database, List<Tier> tiers, LongSupplier runtime) {
        this.database = Objects.requireNonNull(database, "database");
        this.tiers = List.copyOf(tiers);
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    public List<Tier> tiers() {
        return tiers;
    }

    /** Whether reads work; false when the history was disabled after an error. */
    public boolean available() {
        return database.status().enabled();
    }

    /** Short name of a tier's resolution: {@code 1s}, {@code 1m}, {@code 1h}, {@code 1d}. */
    public static String resolutionName(Tier tier) {
        long seconds = tier.seconds();
        if (seconds % 86_400 == 0) {
            return seconds / 86_400 + "d";
        }
        if (seconds % 3_600 == 0) {
            return seconds / 3_600 + "h";
        }
        if (seconds % 60 == 0) {
            return seconds / 60 + "m";
        }
        return seconds + "s";
    }

    /** Validates a series name and labels from a request. */
    public static HistoryRecorder.SeriesKey key(String name, Map<String, String> labels) throws InvalidQueryException {
        MetricDefinition metric = Metrics.ALL.stream()
                .filter(definition -> definition.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new InvalidQueryException("unknown series: " + name));
        try {
            return new HistoryRecorder.SeriesKey(metric, labels);
        } catch (IllegalArgumentException e) {
            throw new InvalidQueryException(e.getMessage());
        }
    }

    /** The series stored so far (known metrics only), sorted by name and labels. */
    public SeriesList series() throws Exception {
        long now = runtime.getAsLong();
        List<HistoryRecorder.SeriesKey> keys = database.read(connection -> {
            List<HistoryRecorder.SeriesKey> found = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement("SELECT name, labels FROM series");
                    ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    parse(rows.getString(1), rows.getString(2)).ifPresent(found::add);
                }
            }
            return found;
        });
        keys.sort(Comparator.comparing(
                        (HistoryRecorder.SeriesKey key) -> key.metric().name())
                .thenComparing(HistoryRecorder.SeriesKey::labelText));
        return new SeriesList(now, List.copyOf(keys));
    }

    /**
     * @param from start in active runtime (inclusive); null for {@code to - 1 h}
     * @param to end (exclusive); null for the current runtime
     * @param resolution {@code 1s}, {@code 1m}, ... or null to choose
     */
    public Result query(HistoryRecorder.SeriesKey key, Long from, Long to, String resolution) throws Exception {
        long now = runtime.getAsLong();
        long end = to == null ? now : to;
        long start = from == null ? Math.max(0, end - DEFAULT_RANGE_SECONDS) : from;
        if (start < 0 || end < start) {
            throw new InvalidQueryException("invalid range: from " + start + " to " + end);
        }
        Tier tier = resolution == null ? choose(key, start, end) : named(resolution);
        long aligned = start - start % tier.seconds();
        if (buckets(aligned, end, tier) > MAX_POINTS) {
            throw new InvalidQueryException("more than " + MAX_POINTS + " points; use a coarser resolution");
        }
        List<HistoryRecorder.Point> points = HistoryRecorder.query(database, key, tier.id(), aligned, end);
        return new Result(tier, start, end, now, points);
    }

    private Tier named(String resolution) throws InvalidQueryException {
        for (Tier tier : tiers) {
            if (resolutionName(tier).equals(resolution)) {
                return tier;
            }
        }
        throw new InvalidQueryException("unknown resolution: " + resolution);
    }

    /**
     * The finest tier whose stored buckets of this series reach back to {@code start}, or to the
     * series' first second if it started later (retention and thinning delete old fine buckets),
     * and that stays within {@link #AUTO_MAX_POINTS}.
     */
    private Tier choose(HistoryRecorder.SeriesKey key, long start, long end) throws Exception {
        for (Tier tier : tiers.subList(0, tiers.size() - 1)) {
            long aligned = start - start % tier.seconds();
            if (buckets(aligned, end, tier) > AUTO_MAX_POINTS) {
                continue;
            }
            HistoryRecorder.Coverage coverage = HistoryRecorder.coverage(database, key, tier.id());
            if (coverage == null) {
                break;
            }
            // Before its first second the series has no data at all, so nothing is missing there.
            long needed = Math.max(aligned, coverage.first() - coverage.first() % tier.seconds());
            if (coverage.oldest() != null && coverage.oldest() <= needed) {
                return tier;
            }
        }
        return tiers.get(tiers.size() - 1);
    }

    private static long buckets(long aligned, long end, Tier tier) {
        return (end - aligned + tier.seconds() - 1) / tier.seconds();
    }

    private static Optional<HistoryRecorder.SeriesKey> parse(String name, String labelText) {
        Map<String, String> labels = new LinkedHashMap<>();
        if (!labelText.isEmpty()) {
            for (String pair : labelText.split("&")) {
                int equals = pair.indexOf('=');
                labels.put(decode(pair.substring(0, equals)), decode(pair.substring(equals + 1)));
            }
        }
        try {
            return Optional.of(key(name, labels));
        } catch (InvalidQueryException e) {
            return Optional.empty(); // written by another version; not offered
        }
    }

    private static String decode(String text) {
        return URLDecoder.decode(text, StandardCharsets.UTF_8);
    }
}
