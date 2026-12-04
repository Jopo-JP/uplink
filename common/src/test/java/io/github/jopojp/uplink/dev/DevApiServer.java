package io.github.jopojp.uplink.dev;

import com.sun.net.httpserver.HttpServer;
import io.github.jopojp.uplink.core.auth.AdminGrants;
import io.github.jopojp.uplink.core.auth.ApiTokens;
import io.github.jopojp.uplink.core.auth.BearerAuthenticator;
import io.github.jopojp.uplink.core.auth.CredentialStore;
import io.github.jopojp.uplink.core.auth.LoginChallenges;
import io.github.jopojp.uplink.core.auth.OperatorLevels;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.RoleAuthorizer;
import io.github.jopojp.uplink.core.auth.SessionAuthenticator;
import io.github.jopojp.uplink.core.auth.Sessions;
import io.github.jopojp.uplink.core.history.HistoryDatabase;
import io.github.jopojp.uplink.core.history.HistoryQueries;
import io.github.jopojp.uplink.core.history.HistoryRecording;
import io.github.jopojp.uplink.core.history.HistorySchema;
import io.github.jopojp.uplink.core.history.Tier;
import io.github.jopojp.uplink.core.http.ApiRoutes;
import io.github.jopojp.uplink.core.http.ApiServices;
import io.github.jopojp.uplink.core.http.EventHub;
import io.github.jopojp.uplink.core.http.LiveEvents;
import io.github.jopojp.uplink.core.http.RequestGuard;
import io.github.jopojp.uplink.core.http.WebServerConfig;
import io.github.jopojp.uplink.core.http.WebServers;
import io.github.jopojp.uplink.core.integration.IntegrationStatus;
import io.github.jopojp.uplink.core.integration.flux.FluxNetwork;
import io.github.jopojp.uplink.core.integration.flux.FluxSeries;
import io.github.jopojp.uplink.core.integration.flux.FluxSource;
import io.github.jopojp.uplink.core.integration.flux.FluxState;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.security.InstanceKey;
import io.github.jopojp.uplink.core.security.KeyPurpose;
import io.github.jopojp.uplink.core.security.SecretHasher;
import io.github.jopojp.uplink.core.server.ServerFacts;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import io.github.jopojp.uplink.core.server.WorldState;
import io.github.jopojp.uplink.core.settings.PlayerSettings;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Uplink's real API (routes, login, sessions, roles, events, settings) with simulated server data,
 * for web development and end-to-end tests without Minecraft. Test code only; never shipped.
 *
 * <p>API on {@code UPLINK_DEV_PORT} (default 25585). A separate control port ({@code
 * UPLINK_DEV_CONTROL_PORT}, default 25586, loopback only) plays the game's part:
 *
 * <ul>
 *   <li>{@code POST /link?code=K7Q2MX&name=Jopo_JP}: the player types {@code /uplink link <code>}
 *   <li>{@code POST /players?add=Kaneda} / {@code ?remove=Kaneda}: players join or leave
 *   <li>{@code POST /lag?ms=31.4}: the overworld's tick time
 * </ul>
 *
 * The player named {@code Jopo_JP} is an admin (operator level 4 and grant).
 */
public final class DevApiServer {
    private static final String ADMIN = "Jopo_JP";

    private final List<WorldSnapshot.Player> players = new ArrayList<>();
    private volatile double overworldMs = 8.5;

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("UPLINK_DEV_PORT", "25585"));
        int controlPort = Integer.parseInt(System.getenv().getOrDefault("UPLINK_DEV_CONTROL_PORT", "25586"));
        new DevApiServer().start(port, controlPort);
    }

    private void start(int port, int controlPort) throws Exception {
        Path dir = Files.createTempDirectory("uplink-dev");
        InstanceKey key = InstanceKey.generate();
        CredentialStore store = CredentialStore.load(dir.resolve("credentials.json"), Runnable::run);
        Sessions sessions = new Sessions(store, new SecretHasher(key, KeyPurpose.SESSION), Clock.systemUTC());
        ApiTokens tokens = new ApiTokens(store, new SecretHasher(key, KeyPurpose.API_TOKEN), Clock.systemUTC());
        // All test logins come from 127.0.0.1, so the per-IP limit is raised; everything else is real.
        LoginChallenges login = new LoginChallenges(Clock.systemUTC(), 1000);
        AdminGrants grants = AdminGrants.load(dir.resolve("admins.json"), Runnable::run);
        UUID admin = id(ADMIN);
        grants.grant(admin, ADMIN, "dev", Instant.now());
        OperatorLevels operators = new OperatorLevels();
        operators.update(Map.of(admin, 4));
        RoleAuthorizer authorizer = new RoleAuthorizer(operators, grants);

        TickStats ticks = new TickStats();
        WorldState world = new WorldState();
        players.add(new WorldSnapshot.Player(admin, ADMIN, 24));
        publishWorld(world);

        ScheduledExecutorService simulation = Executors.newSingleThreadScheduledExecutor();
        simulation.scheduleAtFixedRate(
                () -> {
                    ticks.tickStarted();
                    sleep(5);
                    ticks.tickEnded();
                },
                0,
                50,
                TimeUnit.MILLISECONDS);
        simulation.scheduleAtFixedRate(() -> publishWorld(world), 1, 1, TimeUnit.SECONDS);

        EventHub events = new EventHub();
        LiveEvents.start(events, ticks, world);
        FluxState flux = new FluxState();
        simulation.scheduleAtFixedRate(() -> flux.set(simulatedFlux()), 0, 1, TimeUnit.SECONDS);
        // A real history, recorded live from the simulated ticks, world and Flux networks.
        HistoryDatabase historyDatabase = HistoryDatabase.open(dir.resolve("history.db"), HistorySchema.MIGRATIONS);
        HistoryRecording recording = HistoryRecording.start(
                historyDatabase,
                Tier.DEFAULTS,
                "dev",
                0,
                ticks,
                Map::of,
                world::get,
                () -> FluxSeries.gauges(flux.networks()),
                Clock.systemUTC());
        HistoryQueries history = new HistoryQueries(historyDatabase, Tier.DEFAULTS, recording.recorder()::runtime);
        ServerFacts facts = new ServerFacts(
                "1.20.1",
                "forge",
                "47.4.20",
                "dev",
                false,
                Instant.now(),
                List.of(
                        new ServerFacts.Mod("forge", "Forge", "47.4.20"),
                        new ServerFacts.Mod("minecraft", "Minecraft", "1.20.1"),
                        new ServerFacts.Mod("uplink", "Uplink", "dev")));
        var router = ApiRoutes.create(
                new BearerAuthenticator(tokens, new SessionAuthenticator(sessions, authorizer::isAdmin)),
                authorizer,
                RequestGuard.local(),
                new ApiServices(
                        facts,
                        ticks,
                        world,
                        Optional.of(sessions),
                        Optional.of(login),
                        Optional.of(tokens),
                        authorizer::isAdmin,
                        events,
                        PlayerSettings.load(dir.resolve("settings.json"), Runnable::run),
                        Optional.of(history),
                        () -> List.of(new IntegrationStatus(
                                FluxSource.MOD_ID, "Flux Networks", "7.2.1.15", IntegrationStatus.State.ACTIVE, "")),
                        flux));
        WebServers.start(WebServerConfig.defaults().withPort(port), router);

        HttpServer control = HttpServer.create(new InetSocketAddress("127.0.0.1", controlPort), 0);
        control.createContext("/", exchange -> {
            Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
            String path = exchange.getRequestURI().getPath();
            String answer;
            int status = 200;
            synchronized (players) {
                switch (path) {
                    case "/link" -> {
                        String name = query.getOrDefault("name", ADMIN);
                        answer = login.link(query.getOrDefault("code", ""), new Principal(id(name), name))
                                .toString();
                    }
                    case "/players" -> {
                        if (query.containsKey("add")) {
                            players.add(new WorldSnapshot.Player(id(query.get("add")), query.get("add"), 61));
                        }
                        if (query.containsKey("remove")) {
                            players.removeIf(player -> player.name().equals(query.get("remove")));
                        }
                        answer = players.size() + " players";
                    }
                    case "/lag" -> {
                        overworldMs = Double.parseDouble(query.getOrDefault("ms", "8.5"));
                        answer = "overworld " + overworldMs + " ms";
                    }
                    default -> {
                        status = 404;
                        answer = "unknown";
                    }
                }
            }
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        control.start();
        System.out.println(
                "Uplink dev API on http://127.0.0.1:" + port + ", control on http://127.0.0.1:" + controlPort);
    }

    private void publishWorld(WorldState world) {
        synchronized (players) {
            world.set(new WorldSnapshot(
                    List.copyOf(players),
                    20,
                    List.of(
                            new WorldSnapshot.Dimension(
                                    "minecraft:overworld", 1849, 1287, overworldMs, overworldMs * 2.3),
                            new WorldSnapshot.Dimension("minecraft:the_nether", 212, 164, 2.1, 4.8),
                            new WorldSnapshot.Dimension("minecraft:the_end", 0, 0, null, null))));
        }
    }

    /**
     * Flux networks for UI work: one of the admin's own, one public, one private of another player
     * (visible to the admin only), with energy that drifts over time.
     */
    private static List<FluxNetwork> simulatedFlux() {
        double wave = Math.sin(System.currentTimeMillis() / 20_000.0);
        UUID other = id("Steve");
        return List.of(
                new FluxNetwork(
                        1,
                        "Main base",
                        0x3a7bd5,
                        id(ADMIN),
                        ADMIN,
                        FluxNetwork.Security.PRIVATE,
                        Map.of(other, FluxNetwork.Access.USER),
                        new FluxNetwork.Statistics(
                                120_000 + Math.round(30_000 * wave),
                                98_000 + Math.round(40_000 * wave),
                                4_000_000,
                                250_000_000 + Math.round(50_000_000 * wave),
                                4,
                                11,
                                1,
                                2,
                                35)),
                new FluxNetwork(
                        2,
                        "Spawn grid",
                        0x2ecc71,
                        other,
                        "Steve",
                        FluxNetwork.Security.PUBLIC,
                        Map.of(),
                        new FluxNetwork.Statistics(8_000, 7_500, 200_000, 0, 1, 6, 1, 0, 12)),
                new FluxNetwork(
                        3,
                        "Steve's vault",
                        0xe74c3c,
                        other,
                        "Steve",
                        FluxNetwork.Security.PRIVATE,
                        Map.of(),
                        new FluxNetwork.Statistics(0, 0, 0, 1_000_000_000, 0, 0, 1, 8, 4)));
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> result = new HashMap<>();
        if (raw == null) {
            return result;
        }
        for (String pair : raw.split("&")) {
            String[] parts = pair.split("=", 2);
            result.put(
                    URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                    parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
        }
        return result;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
