package io.github.jopojp.uplink.auth;

import com.mojang.authlib.GameProfile;
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.core.auth.AdminGrants;
import io.github.jopojp.uplink.core.auth.ApiTokens;
import io.github.jopojp.uplink.core.auth.LoginChallenges;
import io.github.jopojp.uplink.core.auth.OperatorLevels;
import io.github.jopojp.uplink.core.auth.RoleAuthorizer;
import io.github.jopojp.uplink.core.auth.CredentialStore;
import io.github.jopojp.uplink.core.auth.Sessions;
import io.github.jopojp.uplink.core.security.CredentialKeyCheck;
import io.github.jopojp.uplink.core.security.InstanceKey;
import io.github.jopojp.uplink.core.security.KeyPurpose;
import io.github.jopojp.uplink.core.security.SecretHasher;
import io.github.jopojp.uplink.core.settings.PlayerSettings;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Access data of the running world: admin grants, operator levels and browser sessions. Owned by
 * the server lifecycle: created on start, closed on stop.
 */
public final class WorldAccess {
    /** Operator levels are refreshed once per second, so losing OP 4 takes effect within 1 s. */
    private static final int REFRESH_TICKS = 20;

    private final ExecutorService writer;
    private final AdminGrants grants;
    private final OperatorLevels operators = new OperatorLevels();
    private final RoleAuthorizer authorizer;
    private final Optional<Sessions> sessions;
    private final Optional<ApiTokens> tokens;
    private final PlayerSettings settings;
    private final Optional<LoginChallenges> login;
    private int ticksUntilRefresh;

    /** Sessions and API tokens share one credential store, so a changed key clears both at once. */
    private record Credentials(Sessions sessions, ApiTokens tokens) {}

    private WorldAccess(
            ExecutorService writer, AdminGrants grants, Optional<Credentials> credentials, PlayerSettings settings) {
        this.writer = writer;
        this.grants = grants;
        this.authorizer = new RoleAuthorizer(operators, grants);
        this.sessions = credentials.map(Credentials::sessions);
        this.tokens = credentials.map(Credentials::tokens);
        this.settings = settings;
        this.login = sessions.map(ignored -> new LoginChallenges(Clock.systemUTC()));
    }

    /**
     * Loads {@code <world>/uplink/admins.json}, {@code credentials.json} and {@code settings.json};
     * called on the server thread while starting. Without an instance key there are no sessions or
     * tokens (logins are disabled).
     */
    public static WorldAccess open(MinecraftServer server, Optional<InstanceKey> instanceKey) {
        ExecutorService writer = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "Uplink writer");
            thread.setDaemon(true);
            return thread;
        });
        Path dir = server.getWorldPath(LevelResource.ROOT)
                .resolve("uplink")
                .toAbsolutePath()
                .normalize();
        AdminGrants grants = AdminGrants.load(dir.resolve("admins.json"), writer);
        grants.problems().forEach(problem -> UplinkMod.LOGGER.warn("Admin grants: {}", problem));
        Optional<Credentials> credentials =
                instanceKey.map(key -> openCredentials(dir.resolve("credentials.json"), writer, key));
        WorldAccess access = new WorldAccess(writer, grants, credentials, openSettings(dir.resolve("settings.json"), writer));
        access.refresh(server);
        return access;
    }

    private static Credentials openCredentials(Path file, ExecutorService writer, InstanceKey key) {
        CredentialStore store = CredentialStore.load(file, writer);
        store.problems().forEach(problem -> UplinkMod.LOGGER.warn("Credentials: {}", problem));
        if (CredentialKeyCheck.reconcile(store, key) == CredentialKeyCheck.Outcome.CLEARED) {
            UplinkMod.LOGGER.warn(
                    "The instance key changed since this world was last used (copied world or new key); "
                            + "deleted all browser sessions and API tokens. Players have to log in again.");
        }
        return new Credentials(
                new Sessions(store, new SecretHasher(key, KeyPurpose.SESSION), Clock.systemUTC()),
                new ApiTokens(store, new SecretHasher(key, KeyPurpose.API_TOKEN), Clock.systemUTC()));
    }

    private static PlayerSettings openSettings(Path file, ExecutorService writer) {
        PlayerSettings settings = PlayerSettings.load(file, writer);
        settings.problems().forEach(problem -> UplinkMod.LOGGER.warn("Personal settings: {}", problem));
        return settings;
    }

    /** Personal settings per player. */
    public PlayerSettings settings() {
        return settings;
    }

    /** API tokens; empty when logins are disabled (no instance key). */
    public Optional<ApiTokens> tokens() {
        return tokens;
    }

    /** The central authorization check for this world. */
    public RoleAuthorizer authorizer() {
        return authorizer;
    }

    /** Browser sessions; empty when logins are disabled (no instance key). */
    public Optional<Sessions> sessions() {
        return sessions;
    }

    /** Login codes; empty when logins are disabled. Open logins end with the server. */
    public Optional<LoginChallenges> login() {
        return login;
    }

    public AdminGrants grants() {
        return grants;
    }

    public OperatorLevels operators() {
        return operators;
    }

    /** Called on the server thread after every tick. */
    public void tick(MinecraftServer server) {
        if (--ticksUntilRefresh <= 0) {
            refresh(server);
        }
    }

    /** Re-reads the operator levels of all granted players (server thread only). */
    public void refresh(MinecraftServer server) {
        ticksUntilRefresh = REFRESH_TICKS;
        Map<UUID, Integer> levels = new HashMap<>();
        for (AdminGrants.Grant grant : grants.list()) {
            // Counts the singleplayer host as level 4, with or without cheats.
            levels.put(grant.id(), server.getProfilePermissions(new GameProfile(grant.id(), grant.name())));
        }
        operators.update(levels);
    }

    /** Finishes pending writes (grants and sessions); called when the server stops. */
    public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                UplinkMod.LOGGER.warn("Admin grants were not written within 10 s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
