package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.metrics.TickSnapshot;
import io.github.jopojp.uplink.core.metrics.TickStats;
import java.util.LinkedHashMap;
import java.util.Map;

/** Server performance routes. See {@code api/openapi.yaml}, tag {@code server}. */
public final class ServerRoutes {
    private ServerRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/server/tick", Access.PLAYER, request -> {
            TickSnapshot tick = services.tickStats().snapshot();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("tps10s", round(tick.tps10s()));
            body.put("tps1m", round(tick.tps1m()));
            body.put("msptMean10s", tick.msptMean10s() == null ? null : round(tick.msptMean10s()));
            body.put("msptMax10s", tick.msptMax10s() == null ? null : round(tick.msptMax10s()));
            body.put("targetTps", TickStats.TARGET_TPS);
            body.put("ticks", tick.ticks());
            return Response.json(200, body);
        });
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
