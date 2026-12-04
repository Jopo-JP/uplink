package io.github.jopojp.uplink.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.core.command.CommandAccess;
import io.github.jopojp.uplink.core.history.HistoryBackups;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/**
 * {@code /uplink history backup} (admins): copies the history database to {@code
 * <world>/uplink/backups/} with SQLite's online backup, off the server thread.
 */
final class HistoryCommand {
    private HistoryCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("history")
                .requires(UplinkCommand.requires(CommandAccess.ADMIN))
                .then(Commands.literal("backup").executes(HistoryCommand::backup));
    }

    private static int backup(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Optional<HistoryBackups> backups = UplinkMod.historyBackups();
        if (backups.isEmpty()) {
            source.sendFailure(Component.literal("The history is not recording (see /uplink status)"));
            return 0;
        }
        MinecraftServer server = source.getServer();
        source.sendSuccess(() -> Component.literal("Backing up the history..."), false);
        backups.get().create().whenComplete((file, failure) -> server.execute(() -> {
            if (failure != null) {
                Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
                UplinkMod.LOGGER.error("History backup failed: {}", cause.toString());
                source.sendFailure(Component.literal("History backup failed: " + cause.getMessage()));
            } else {
                String name = "uplink/backups/" + file.getFileName();
                UplinkMod.LOGGER.info("History backed up to {} (by {})", file, source.getTextName());
                source.sendSuccess(() -> Component.literal("History backed up to " + name), true);
            }
        }));
        return 1;
    }
}
