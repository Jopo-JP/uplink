package io.github.jopojp.uplink;

import io.github.jopojp.uplink.core.ServerKind;
import io.github.jopojp.uplink.core.UplinkInfo;
import io.github.jopojp.uplink.auth.WorldAccess;
import io.github.jopojp.uplink.core.UplinkLifecycle;
import io.github.jopojp.uplink.core.auth.Authenticator;
import io.github.jopojp.uplink.core.auth.BearerAuthenticator;
import io.github.jopojp.uplink.core.auth.RoleAuthorizer;
import io.github.jopojp.uplink.core.auth.SessionAuthenticator;
import io.github.jopojp.uplink.core.config.ConfigLoader;
import io.github.jopojp.uplink.core.config.UplinkConfig;
import io.github.jopojp.uplink.core.history.HistoryBackups;
import io.github.jopojp.uplink.core.integration.Integrations;
import io.github.jopojp.uplink.core.integration.flux.FluxSeries;
import io.github.jopojp.uplink.core.integration.flux.FluxState;
import io.github.jopojp.uplink.integration.UplinkIntegrations;
import io.github.jopojp.uplink.core.history.HistoryDatabase;
import io.github.jopojp.uplink.core.history.HistoryQueries;
import io.github.jopojp.uplink.core.history.HistoryRecorder;
import io.github.jopojp.uplink.core.history.HistoryRecording;
import io.github.jopojp.uplink.core.history.HistorySchema;
import io.github.jopojp.uplink.core.history.Tier;
import io.github.jopojp.uplink.core.http.ApiRoutes;
import io.github.jopojp.uplink.core.http.ApiServices;
import io.github.jopojp.uplink.core.http.EventHub;
import io.github.jopojp.uplink.core.http.LiveEvents;
import io.github.jopojp.uplink.core.http.Router;
import io.github.jopojp.uplink.core.http.WebServer;
import io.github.jopojp.uplink.core.http.WebServerConfig;
import io.github.jopojp.uplink.core.http.WebServerUnavailableException;
import io.github.jopojp.uplink.core.http.WebServers;
import io.github.jopojp.uplink.core.http.WebUi;
import io.github.jopojp.uplink.core.metrics.TickSnapshot;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.server.ServerFacts;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import io.github.jopojp.uplink.core.security.InstanceKey;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import io.github.jopojp.uplink.server.WorldSampler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Minecraft-side entry shared by all loaders. Loader entrypoints delegate here.
 *
 * <p>Uplink only runs on the logical server: it starts when a dedicated or integrated server starts
 * and stops with it. Nothing here touches client-only classes.
 */
public final class UplinkMod {
    public static final Logger LOGGER = LoggerFactory.getLogger(UplinkInfo.MOD_ID);
    public static final String MINECRAFT = /*$ minecraft*/"1.20.1";

    private static final UplinkLifecycle LIFECYCLE = new UplinkLifecycle(new UplinkLifecycle.Listener() {
        @Override
        public void onStart(ServerKind kind) {
            LOGGER.info("{} starting on {} server", UplinkInfo.NAME, kind.name().toLowerCase(java.util.Locale.ROOT));
            tickStats = new TickStats();
            facts = collectFacts(kind);
            integrations = startIntegrations(facts);
            worldSampler = new WorldSampler(integrations, flux);
            loadInstanceKey();
            worldAccess = WorldAccess.open(server, Optional.ofNullable(instanceKey));
            UplinkConfig config = loadConfig();
            openHistory(config.history());
            startWebServer(config.web());
        }

        @Override
        public void onStop() {
            stopWebServer();
            closeHistory();
            integrations.stop();
            integrations = Integrations.none();
            flux.set(List.of());
            if (worldAccess != null) {
                worldAccess.close();
                worldAccess = null;
            }
            server = null;
            LOGGER.info("{} stopped", UplinkInfo.NAME);
        }
    });

    private static volatile Path configDir;
    private static volatile String loader;
    private static volatile Supplier<List<ServerFacts.Mod>> mods = List::of;
    private static volatile ServerFacts facts;
    private static volatile MinecraftServer server;
    private static volatile WorldAccess worldAccess;
    private static volatile InstanceKey instanceKey;
    /** Replaced on every server start, so a new singleplayer world starts with fresh numbers. */
    private static volatile TickStats tickStats = new TickStats();
    private static volatile Integrations integrations = Integrations.none();
    private static final FluxState flux = new FluxState();
    private static volatile WorldSampler worldSampler = new WorldSampler(integrations, flux);
    private static volatile WebServer webServer;
    private static volatile HistoryDatabase history;
    private static volatile HistoryRecording recording;
    private static volatile HistoryBackups backups;
    private static volatile EventHub events;
    private static volatile String webServerUrl;

    private UplinkMod() {}

    /**
     * @param configDir the loader's config directory; Uplink reads {@code uplink.json} from it
     */
    public static void init(String loader, Path configDir, Supplier<List<ServerFacts.Mod>> mods) {
        UplinkMod.configDir = configDir;
        UplinkMod.loader = loader;
        UplinkMod.mods = mods;
        LOGGER.info("{} {} loaded on Minecraft {} ({})", UplinkInfo.NAME, UplinkInfo.version(), MINECRAFT, loader);
    }

    public static void onServerStarting(MinecraftServer server) {
        UplinkMod.server = server;
        LIFECYCLE.serverStarting(server.isDedicatedServer() ? ServerKind.DEDICATED : ServerKind.INTEGRATED);
    }

    public static void onServerStopped(MinecraftServer server) {
        LIFECYCLE.serverStopped();
    }

    /** Versions, loader, start time and mods of the running server, if one runs. */
    public static Optional<ServerFacts> facts() {
        return Optional.ofNullable(facts);
    }

    private static ServerFacts collectFacts(ServerKind kind) {
        List<ServerFacts.Mod> installed;
        try {
            installed = mods.get();
        } catch (RuntimeException e) {
            LOGGER.warn("Cannot read the mod list: {}", e.toString());
            installed = List.of();
        }
        String loaderMod = loader.equals("fabric") ? "fabricloader" : loader;
        return new ServerFacts(
                MINECRAFT,
                loader,
                ServerFacts.versionOf(installed, loaderMod),
                UplinkInfo.version(),
                kind == ServerKind.INTEGRATED,
                Instant.now(),
                installed);
    }

    /** Grants, operator levels and sessions of the running world. */
    public static Optional<WorldAccess> worldAccess() {
        return Optional.ofNullable(worldAccess);
    }

    /** Current tick statistics of the running (or last) server. */
    public static TickSnapshot tickSnapshot() {
        return tickStats.snapshot();
    }

    /** Detected integrations of the running server. */
    public static Integrations integrations() {
        return integrations;
    }

    /** Latest Flux networks (empty without the Flux integration), sampled once per second. */
    public static FluxState flux() {
        return flux;
    }

    private static Integrations startIntegrations(ServerFacts facts) {
        return Integrations.start(UplinkIntegrations.specs(), modId -> facts.mods().stream()
                .filter(mod -> mod.id().equals(modId))
                .map(ServerFacts.Mod::version)
                .findFirst());
    }

    /** Latest players and dimensions, sampled once per second. */
    public static WorldSnapshot world() {
        return worldSampler.state().get();
    }

    /** Called on the server thread before a dimension ticks. */
    public static void onLevelTickStart(ServerLevel level) {
        worldSampler.levelTickStarted(level);
    }

    /** Called on the server thread after a dimension ticked. */
    public static void onLevelTickEnd(ServerLevel level) {
        worldSampler.levelTickEnded(level);
    }

    /** Called on the server thread at the start of every server tick. */
    public static void onServerTickStart() {
        tickStats.tickStarted();
    }

    /** Called on the server thread at the end of every server tick. */
    public static void onServerTickEnd() {
        tickStats.tickEnded();
        MinecraftServer running = server;
        if (running != null) {
            worldSampler.serverTickEnded(running);
        }
        WorldAccess access = worldAccess;
        MinecraftServer current = server;
        if (access != null && current != null) {
            access.tick(current);
        }
    }

    /** The address the web server listens on, if it is running. */
    public static Optional<String> webServerUrl() {
        return Optional.ofNullable(webServerUrl);
    }

    /** Reads {@code uplink.json} on every server start, so edits apply to the next start or world. */
    private static UplinkConfig loadConfig() {
        Path file = configDir.resolve("uplink.json");
        ConfigLoader.Result result = ConfigLoader.standard().load(file);
        result.problems().forEach(problem -> LOGGER.warn("Config: {}", problem));
        if (result.written()) {
            LOGGER.info("Wrote config {}", file);
        }
        return result.config();
    }

    /** The instance key, if it could be loaded. Logins and API tokens need it. */
    public static Optional<InstanceKey> instanceKey() {
        return Optional.ofNullable(instanceKey);
    }

    private static void loadInstanceKey() {
        Path file = configDir.resolve("uplink").resolve("instance.key");
        try {
            InstanceKey.LoadResult result = InstanceKey.loadOrCreate(file);
            instanceKey = result.key();
            switch (result.status()) {
                case CREATED -> LOGGER.info("Created instance key {} ({})", file, instanceKey.fingerprint());
                case LOADED -> LOGGER.debug("Loaded instance key ({})", instanceKey.fingerprint());
                case REPLACED_CORRUPT -> LOGGER.warn(
                        "Instance key {} was not valid; moved it aside and created a new one ({}). "
                                + "Existing logins and API tokens are no longer valid.",
                        file,
                        instanceKey.fingerprint());
            }
        } catch (IOException | RuntimeException e) {
            instanceKey = null;
            LOGGER.error("Cannot load or create instance key {}, logins are disabled: {}", file, e.toString());
        }
    }

    /** Opens {@code <world>/uplink/history.db} (fast: open and migrate) while the server starts. */
    private static void openHistory(UplinkConfig.History settings) {
        if (!settings.enabled()) {
            LOGGER.info("History is off in the config");
            return;
        }
        Path file = server.getWorldPath(LevelResource.ROOT)
                .resolve("uplink")
                .resolve("history.db")
                .toAbsolutePath()
                .normalize();
        HistoryDatabase database = HistoryDatabase.open(file, HistorySchema.MIGRATIONS);
        if (database.status().enabled()) {
            String version = UplinkInfo.version();
            database.submit(connection -> {
                try (var insert = connection.prepareStatement(
                        "INSERT OR IGNORE INTO meta (key, value) VALUES ('created_with', ?)")) {
                    insert.setString(1, version);
                    insert.executeUpdate();
                }
            });
            LOGGER.info("History: {} (schema {})", file, database.status().schemaVersion());
            backups = new HistoryBackups(
                    database, file.getParent().resolve("backups"), HistoryBackups.DEFAULT_KEEP, Clock.systemUTC());
            WorldSampler sampler = worldSampler;
            recording = HistoryRecording.start(
                    database,
                    Tier.DEFAULTS,
                    version,
                    settings.maxSizeBytes(),
                    tickStats,
                    () -> sampler.levelTicks().all(),
                    () -> sampler.state().get(),
                    () -> FluxSeries.gauges(flux.networks()),
                    Clock.systemUTC());
        }
        history = database;
    }

    private static void closeHistory() {
        backups = null;
        HistoryRecording active = recording;
        recording = null;
        if (active != null) {
            active.close();
        }
        HistoryDatabase database = history;
        history = null;
        if (database != null) {
            database.close();
        }
    }

    /** History backups; empty when the history is not recording. */
    public static Optional<HistoryBackups> historyBackups() {
        return Optional.ofNullable(backups);
    }

    /** The running recorder (runtime, storage); empty when not recording. */
    public static Optional<HistoryRecorder> historyRecorder() {
        return Optional.ofNullable(recording).map(HistoryRecording::recorder);
    }

    /** The history database while a server runs; empty when off in the config. */
    public static Optional<HistoryDatabase> history() {
        return Optional.ofNullable(history);
    }

    private static void startWebServer(UplinkConfig.Web web) {
        WebServerConfig config = web.toServerConfig();
        if (!config.enabled()) {
            LOGGER.info("Web server disabled in the config");
            return;
        }
        RoleAuthorizer authorizer = worldAccess.authorizer();
        Authenticator sessionAuthenticator = worldAccess.sessions()
                .<Authenticator>map(sessions -> new SessionAuthenticator(sessions, authorizer::isAdmin))
                .orElse(Authenticator.none());
        // API tokens (Authorization: Bearer) first, browser sessions otherwise.
        Authenticator authenticator = worldAccess.tokens()
                .<Authenticator>map(tokens -> new BearerAuthenticator(tokens, sessionAuthenticator))
                .orElse(sessionAuthenticator);
        WebUi webUi = WebUi.bundled();
        if (webUi.isEmpty()) {
            LOGGER.warn("This Uplink jar was built without the web UI; only the API is available");
        }
        EventHub hub = new EventHub();
        LiveEvents.start(hub, tickStats, worldSampler.state());
        Router router = ApiRoutes.create(
                authenticator,
                authorizer,
                web.requestGuard(),
                new ApiServices(
                        facts,
                        tickStats,
                        worldSampler.state(),
                        worldAccess.sessions(),
                        worldAccess.login(),
                        worldAccess.tokens(),
                        authorizer::isAdmin,
                        hub,
                        worldAccess.settings(),
                        Optional.ofNullable(recording)
                                .map(active -> new HistoryQueries(
                                        active.database(), Tier.DEFAULTS, active.recorder()::runtime)),
                        () -> integrations.statuses(),
                        flux),
                webUi);
        try {
            webServer = WebServers.start(config, router);
            events = hub;
            webServerUrl = "http://" + config.bind() + ":" + webServer.port();
            LOGGER.info("Web server listening on {}", webServerUrl);
            web.publicUrl().ifPresent(url -> LOGGER.info("Public URL: {}", url));
            if (!web.trustedProxies().isEmpty()) {
                LOGGER.info("Trusting X-Forwarded-* headers from {}", web.trustedProxies());
            }
            if (config.bindsAllInterfaces()) {
                LOGGER.warn(
                        "Web server is bound to all interfaces ({}). Expose it only through a reverse proxy with HTTPS.",
                        config.bind());
            }
        } catch (WebServerUnavailableException e) {
            // The game keeps running without the web server.
            hub.close();
            LOGGER.error("Web server not started: {}", e.getMessage());
        }
    }

    private static void stopWebServer() {
        EventHub hub = events;
        if (hub != null) {
            // Close open event streams first, so the web server can stop without waiting.
            hub.close();
            events = null;
        }
        if (webServer != null) {
            webServerUrl = null;
            webServer.stop();
            webServer = null;
        }
    }
}
