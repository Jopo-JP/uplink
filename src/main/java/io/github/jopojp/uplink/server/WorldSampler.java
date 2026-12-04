package io.github.jopojp.uplink.server;

import io.github.jopojp.uplink.core.integration.Integrations;
import io.github.jopojp.uplink.core.integration.flux.FluxSource;
import io.github.jopojp.uplink.core.integration.flux.FluxState;
import io.github.jopojp.uplink.core.metrics.TickSnapshot;
import io.github.jopojp.uplink.core.server.LevelTicks;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import io.github.jopojp.uplink.core.server.WorldState;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Samples players, dimensions and integration data (Flux networks) on the server thread once per
 * second, and measures each dimension's tick. Only cheap in-memory reads; no I/O.
 */
public final class WorldSampler {
    private static final int SAMPLE_TICKS = 20;

    private final WorldState state = new WorldState();
    private final LevelTicks levelTicks = new LevelTicks();
    private final Integrations integrations;
    private final FluxState flux;
    private int ticksUntilSample;

    public WorldSampler(Integrations integrations, FluxState flux) {
        this.integrations = integrations;
        this.flux = flux;
    }

    public WorldState state() {
        return state;
    }

    /** Tick measurements per dimension, for the history. */
    public LevelTicks levelTicks() {
        return levelTicks;
    }

    public void levelTickStarted(ServerLevel level) {
        levelTicks.started(id(level));
    }

    public void levelTickEnded(ServerLevel level) {
        levelTicks.ended(id(level));
    }

    /** Called on the server thread after every server tick. */
    public void serverTickEnded(MinecraftServer server) {
        if (--ticksUntilSample > 0) {
            return;
        }
        ticksUntilSample = SAMPLE_TICKS;
        List<WorldSnapshot.Player> players = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            players.add(new WorldSnapshot.Player(player.getUUID(), player.getGameProfile().getName(), ping(player)));
        }
        List<WorldSnapshot.Dimension> dimensions = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            int entities = 0;
            for (var ignored : level.getAllEntities()) {
                entities++;
            }
            String id = id(level);
            Optional<TickSnapshot> tick = levelTicks.snapshot(id);
            dimensions.add(new WorldSnapshot.Dimension(
                    id,
                    level.getChunkSource().getLoadedChunksCount(),
                    entities,
                    tick.map(TickSnapshot::msptMean10s).orElse(null),
                    tick.map(TickSnapshot::msptMax10s).orElse(null)));
        }
        state.set(new WorldSnapshot(players, server.getMaxPlayers(), dimensions));
        // Flux reads must run on the server thread; a failure disables only the integration.
        integrations
                .active(FluxSource.MOD_ID)
                .flatMap(handle -> handle.call(source -> ((FluxSource) source).networks()))
                .ifPresent(flux::set);
    }

    private static String id(ServerLevel level) {
        return level.dimension().location().toString();
    }

    private static int ping(ServerPlayer player) {
        //? if >=1.20.2 {
        /*return player.connection.latency();
        *///?} else {
        return player.latency;
        //?}
    }
}
