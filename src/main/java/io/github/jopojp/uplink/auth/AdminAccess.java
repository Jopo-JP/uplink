package io.github.jopojp.uplink.auth;

import com.mojang.authlib.GameProfile;
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.core.auth.AdminGrants;
import io.github.jopojp.uplink.core.auth.OperatorLevels;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Admin grants and operator levels of the running server. Owned by the server lifecycle: created
 * on start, closed on stop.
 */
public final class AdminAccess {
    /** Operator levels are refreshed once per second, so losing OP 4 takes effect within 1 s. */
    private static final int REFRESH_TICKS = 20;

    private final ExecutorService writer;
    private final AdminGrants grants;
    private final OperatorLevels operators = new OperatorLevels();
    private int ticksUntilRefresh;

    private AdminAccess(ExecutorService writer, AdminGrants grants) {
        this.writer = writer;
        this.grants = grants;
    }

    /** Loads {@code <world>/uplink/admins.json}; called on the server thread while starting. */
    public static AdminAccess open(MinecraftServer server) {
        ExecutorService writer = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "Uplink writer");
            thread.setDaemon(true);
            return thread;
        });
        Path file = server.getWorldPath(LevelResource.ROOT)
                .resolve("uplink")
                .resolve("admins.json")
                .toAbsolutePath()
                .normalize();
        AdminGrants grants = AdminGrants.load(file, writer);
        grants.problems().forEach(problem -> UplinkMod.LOGGER.warn("Admin grants: {}", problem));
        AdminAccess access = new AdminAccess(writer, grants);
        access.refresh(server);
        return access;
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

    /** Finishes pending writes; called when the server stops. */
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
