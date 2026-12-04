package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.Scopes;
import io.github.jopojp.uplink.core.history.HistoryQueries;
import io.github.jopojp.uplink.core.history.HistoryRecorder;
import io.github.jopojp.uplink.core.history.Tier;
import io.github.jopojp.uplink.core.integration.flux.FluxSeries;
import io.github.jopojp.uplink.core.metrics.CounterAggregate;
import io.github.jopojp.uplink.core.metrics.GaugeAggregate;
import io.github.jopojp.uplink.core.metrics.HistogramAggregate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** History routes. See {@code api/openapi.yaml}, tag {@code history}. */
public final class HistoryRoutes {
    private static final Logger LOGGER = LoggerFactory.getLogger(HistoryRoutes.class);
    /** Query parameters that are not labels. */
    private static final Set<String> RESERVED = Set.of("series", "from", "to", "resolution");

    private HistoryRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/history/series", Access.PLAYER, Scopes.SERVER_READ, request -> {
            Optional<HistoryQueries> history = available(services);
            if (history.isEmpty()) {
                return unavailable();
            }
            try {
                HistoryQueries.SeriesList list = history.get().series();
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("runtimeSeconds", list.runtimeSeconds());
                body.put(
                        "resolutions",
                        history.get().tiers().stream()
                                .map(HistoryRoutes::resolution)
                                .toList());
                body.put(
                        "series",
                        list.series().stream()
                                .filter(key -> visible(key, request, services))
                                .map(HistoryRoutes::series)
                                .toList());
                return Response.json(200, body);
            } catch (Exception e) {
                return failed(e);
            }
        });
        router.add("GET", "/api/v1/history", Access.PLAYER, Scopes.SERVER_READ, request -> {
            Optional<HistoryQueries> history = available(services);
            if (history.isEmpty()) {
                return unavailable();
            }
            Map<String, String> query = request.query();
            try {
                String name = query.get("series");
                if (name == null || name.isEmpty()) {
                    throw new HistoryQueries.InvalidQueryException("the series parameter is required");
                }
                Map<String, String> labels = new HashMap<>(query);
                labels.keySet().removeAll(RESERVED);
                HistoryRecorder.SeriesKey key = HistoryQueries.key(name, labels);
                if (!visible(key, request, services)) {
                    return Response.problem(403, "You may not see this series");
                }
                HistoryQueries.Result result =
                        history.get().query(key, number(query, "from"), number(query, "to"), query.get("resolution"));
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("series", series(key));
                body.put("resolution", HistoryQueries.resolutionName(result.tier()));
                body.put("resolutionSeconds", result.tier().seconds());
                body.put("from", result.from());
                body.put("to", result.to());
                body.put("runtimeSeconds", result.runtimeSeconds());
                body.put(
                        "points",
                        result.points().stream()
                                .map(point -> point(point, result.tier()))
                                .toList());
                return Response.json(200, body);
            } catch (HistoryQueries.InvalidQueryException e) {
                return Response.problem(400, e.getMessage());
            } catch (Exception e) {
                return failed(e);
            }
        });
    }

    /** Flux series follow the network's visibility (#32); everything else is server data. */
    private static boolean visible(HistoryRecorder.SeriesKey key, Request request, ApiServices services) {
        Optional<Principal> viewer = request.principal();
        boolean admin = viewer.map(services.isAdmin()::test).orElse(false);
        return FluxSeries.visible(key, services.flux().networks(), viewer.map(Principal::id), admin);
    }

    private static Optional<HistoryQueries> available(ApiServices services) {
        return services.history().filter(HistoryQueries::available);
    }

    private static Response unavailable() {
        return Response.problem(503, "History is not available");
    }

    private static Response failed(Exception e) {
        LOGGER.warn("History query failed: {}", e.toString());
        return Response.problem(503, "History is not available");
    }

    private static Long number(Map<String, String> query, String name) throws HistoryQueries.InvalidQueryException {
        String value = query.get(name);
        if (value == null) {
            return null;
        }
        try {
            long parsed = Long.parseLong(value);
            if (parsed < 0) {
                throw new NumberFormatException();
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new HistoryQueries.InvalidQueryException(name + " must be a non-negative integer");
        }
    }

    private static Map<String, Object> resolution(Tier tier) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", HistoryQueries.resolutionName(tier));
        entry.put("seconds", tier.seconds());
        entry.put("retentionSeconds", tier.retentionSeconds() == 0 ? null : tier.retentionSeconds());
        return entry;
    }

    private static Map<String, Object> series(HistoryRecorder.SeriesKey key) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", key.metric().name());
        entry.put("type", key.metric().type().name().toLowerCase(Locale.ROOT));
        entry.put("unit", key.metric().unit());
        entry.put("description", key.metric().description());
        entry.put("labels", new java.util.TreeMap<>(key.labels()));
        return entry;
    }

    private static Map<String, Object> point(HistoryRecorder.Point point, Tier tier) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("runtime", point.runtime());
        entry.put("time", point.time().toString());
        if (point.aggregate() instanceof GaugeAggregate gauge) {
            entry.put("count", gauge.count());
            entry.put("mean", round(gauge.mean()));
            entry.put("min", round(gauge.min()));
            entry.put("max", round(gauge.max()));
        } else if (point.aggregate() instanceof CounterAggregate counter) {
            entry.put("delta", counter.delta());
            entry.put("rate", round(counter.delta() / (double) tier.seconds()));
        } else if (point.aggregate() instanceof HistogramAggregate histogram) {
            entry.put("count", histogram.count());
            entry.put("mean", round(histogram.mean()));
            entry.put("max", round(histogram.max()));
            for (Map.Entry<String, Double> quantile :
                    List.of(Map.entry("p50", 0.5), Map.entry("p95", 0.95), Map.entry("p99", 0.99))) {
                entry.put(quantile.getKey(), round(histogram.percentile(quantile.getValue())));
            }
        }
        return entry;
    }

    private static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }
}
