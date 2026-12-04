package io.github.jopojp.uplink.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.core.UplinkInfo;
import io.github.jopojp.uplink.core.command.CommandAccess;
import io.github.jopojp.uplink.core.command.CommandPermissions;
import io.github.jopojp.uplink.core.command.CommandSender;
import io.github.jopojp.uplink.core.history.HistoryRecorder;
import io.github.jopojp.uplink.core.integration.IntegrationStatus;
import io.github.jopojp.uplink.core.integration.flux.FluxSource;
import io.github.jopojp.uplink.core.metrics.JvmStats;
import io.github.jopojp.uplink.core.metrics.TickSnapshot;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The {@code /uplink} command tree. Every node uses Uplink's own permission check through
 * {@link #requires(CommandAccess)}, which hides it from the command tree and blocks execution.
 */
public final class UplinkCommand {
    private UplinkCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(UplinkInfo.MOD_ID)
                .requires(requires(CommandAccess.EVERYONE))
                .executes(context -> {
                    context.getSource()
                            .sendSuccess(
                                    () -> Component.literal(UplinkInfo.NAME + " " + UplinkInfo.version() + " (Minecraft "
                                            + UplinkMod.MINECRAFT + ")"),
                                    false);
                    return 1;
                })
                .then(Commands.literal("status")
                        .requires(requires(CommandAccess.ADMIN))
                        .executes(context -> {
                            String web = UplinkMod.webServerUrl()
                                    .map(url -> "listening on " + url)
                                    .orElse("not running");
                            TickSnapshot tick = UplinkMod.tickSnapshot();
                            String mspt = tick.msptMean10s() == null
                                    ? "-"
                                    : String.format(Locale.ROOT, "%.1f ms", tick.msptMean10s());
                            String tps = String.format(
                                    Locale.ROOT,
                                    "TPS %.1f (1m %.1f), MSPT %s%s",
                                    tick.tps10s(),
                                    tick.tps1m(),
                                    mspt,
                                    tick.paused() ? " (paused)" : "");
                            UplinkMod.facts().ifPresent(facts -> {
                                long minutes = java.time.Duration.between(facts.startedAt(), java.time.Instant.now())
                                        .toMinutes();
                                String server = String.format(
                                        Locale.ROOT,
                                        "Server: %s %s, %d mods, up %d min",
                                        facts.loaderName(),
                                        facts.loaderVersion(),
                                        facts.mods().size(),
                                        minutes);
                                context.getSource().sendSuccess(() -> Component.literal(server), false);
                            });
                            context.getSource().sendSuccess(() -> Component.literal("Web server: " + web), false);
                            String historyLine = UplinkMod.history()
                                    .map(database -> {
                                        var history = database.status();
                                        return history.enabled()
                                                ? "History: recording (schema " + history.schemaVersion() + ", "
                                                        + UplinkMod.historyRecorder()
                                                                .map(UplinkCommand::historyUsage)
                                                                .orElse("")
                                                        + history.droppedWrites() + " writes dropped)"
                                                : "History: disabled, " + history.reason();
                                    })
                                    .orElse("History: off in the config");
                            context.getSource().sendSuccess(() -> Component.literal(historyLine), false);
                            for (IntegrationStatus integration :
                                    UplinkMod.integrations().statuses()) {
                                String line = integrationLine(integration);
                                context.getSource().sendSuccess(() -> Component.literal(line), false);
                            }
                            context.getSource().sendSuccess(() -> Component.literal(tps), false);
                            JvmStats.Snapshot jvm = JvmStats.snapshot();
                            String memory = String.format(
                                    Locale.ROOT,
                                    "JVM: %.1f / %.1f GiB, CPU %s",
                                    jvm.usedBytes() / 1073741824.0,
                                    jvm.maxBytes() / 1073741824.0,
                                    jvm.processCpuLoad() == null
                                            ? "-"
                                            : String.format(Locale.ROOT, "%.0f%%", jvm.processCpuLoad() * 100));
                            context.getSource().sendSuccess(() -> Component.literal(memory), false);
                            WorldSnapshot world = UplinkMod.world();
                            String players = String.format(
                                    Locale.ROOT, "Players: %d/%d", world.players().size(), world.maxPlayers());
                            context.getSource().sendSuccess(() -> Component.literal(players), false);
                            for (WorldSnapshot.Dimension dimension : world.dimensions()) {
                                String line = String.format(
                                        Locale.ROOT,
                                        "%s: %d chunks, %d entities, tick %s",
                                        dimension.id(),
                                        dimension.loadedChunks(),
                                        dimension.entities(),
                                        dimension.tickMsMean10s() == null
                                                ? "-"
                                                : String.format(Locale.ROOT, "%.1f ms", dimension.tickMsMean10s()));
                                context.getSource().sendSuccess(() -> Component.literal(line), false);
                            }
                            return 1;
                        }))
                .then(AdminCommand.node())
                .then(SessionsCommand.node())
                .then(LinkCommand.node())
                .then(TokenCommand.node())
                .then(HistoryCommand.node());
        dispatcher.register(root);
    }

    static Predicate<CommandSourceStack> requires(CommandAccess access) {
        return source -> CommandPermissions.allows(access, sender(source));
    }

    static CommandSender sender(CommandSourceStack source) {
        int level = permissionLevel(source);
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return CommandSender.other(level);
        }
        MinecraftServer server = source.getServer();
        boolean owner = !server.isDedicatedServer() && server.isSingleplayerOwner(player.getGameProfile());
        return CommandSender.player(level, owner);
    }

    private static int permissionLevel(CommandSourceStack source) {
        for (int level = CommandSender.MAX_PERMISSION_LEVEL; level > 0; level--) {
            if (source.hasPermission(level)) {
                return level;
            }
        }
        return 0;
    }

    /** E.g. {@code "3600 s recorded, 12.4 of 1024 MiB, "}. */
    private static String historyUsage(HistoryRecorder recorder) {
        HistoryRecorder.Storage storage = recorder.storage();
        double used = storage.usedBytes() / (1024.0 * 1024.0);
        String budget = storage.budgetBytes() == 0
                ? String.format(Locale.ROOT, "%.1f MiB", used)
                : String.format(Locale.ROOT, "%.1f of %d MiB", used, storage.budgetBytes() / (1024 * 1024));
        String thinned = storage.thinnedRows() == 0 ? "" : ", " + storage.thinnedRows() + " buckets thinned";
        return recorder.runtime() + " s recorded, " + budget + thinned + ", ";
    }

    /** E.g. {@code "Flux Networks 7.2.1.15: active, 3 networks"}. */
    private static String integrationLine(IntegrationStatus status) {
        String name = status.version() == null ? status.name() : status.name() + " " + status.version();
        return switch (status.state()) {
            case NOT_INSTALLED -> status.name() + ": not installed";
            case ACTIVE -> name + ": active"
                    + (status.modId().equals(FluxSource.MOD_ID)
                            ? ", " + UplinkMod.flux().networks().size() + " networks"
                            : "");
            case UNSUPPORTED_VERSION, FAILED -> name + ": off, " + status.detail();
        };
    }
}
