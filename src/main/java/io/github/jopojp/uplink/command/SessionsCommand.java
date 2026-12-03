package io.github.jopojp.uplink.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.auth.WorldAccess;
import io.github.jopojp.uplink.core.auth.CredentialStore;
import io.github.jopojp.uplink.core.auth.Sessions;
import io.github.jopojp.uplink.core.command.CommandAccess;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /uplink sessions} lists and ends the browser sessions of the calling player; admins can
 * end the sessions of other players with {@code /uplink sessions revoke <players>}.
 */
final class SessionsCommand {
    private SessionsCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("sessions")
                .requires(UplinkCommand.requires(CommandAccess.EVERYONE))
                .executes(SessionsCommand::list)
                .then(Commands.literal("revoke")
                        .executes(SessionsCommand::revokeOwn)
                        .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .requires(UplinkCommand.requires(CommandAccess.ADMIN))
                                .executes(SessionsCommand::revokeOthers)));
    }

    private static int list(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        Optional<Sessions> sessions = sessions(source);
        if (sessions.isEmpty()) {
            return 0;
        }
        List<CredentialStore.Entry> own = sessions.get().list(player.getUUID());
        if (own.isEmpty()) {
            source.sendSuccess(() -> Component.literal("No browser is logged in with your account"), false);
            return 0;
        }
        Instant now = Instant.now();
        source.sendSuccess(() -> Component.literal("Browsers logged in with your account (" + own.size() + "):"), false);
        for (CredentialStore.Entry entry : own) {
            String line = "- logged in " + ago(entry.createdAt(), now) + ", last used " + ago(entry.lastSeenAt(), now);
            source.sendSuccess(() -> Component.literal(line), false);
        }
        source.sendSuccess(() -> Component.literal("Log all of them out with /uplink sessions revoke"), false);
        return own.size();
    }

    private static int revokeOwn(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        Optional<Sessions> sessions = sessions(source);
        if (sessions.isEmpty()) {
            return 0;
        }
        int ended = sessions.get().revokeAll(player.getUUID());
        source.sendSuccess(() -> Component.literal("Logged out " + ended + " browser(s)"), false);
        return ended;
    }

    private static int revokeOthers(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(context, "players");
        CommandSourceStack source = context.getSource();
        Optional<Sessions> sessions = sessions(source);
        if (sessions.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (GameProfile profile : profiles) {
            int ended = sessions.get().revokeAll(profile.getId());
            total += ended;
            UplinkMod.LOGGER.info(
                    "Ended {} browser session(s) of {} (by {})", ended, profile.getName(), source.getTextName());
            source.sendSuccess(
                    () -> Component.literal("Logged out " + ended + " browser(s) of " + profile.getName()), true);
        }
        return total;
    }

    private static Optional<Sessions> sessions(CommandSourceStack source) {
        Optional<Sessions> sessions = UplinkMod.worldAccess().flatMap(WorldAccess::sessions);
        if (sessions.isEmpty()) {
            source.sendFailure(Component.literal("Browser logins are not available (see the server log)"));
        }
        return sessions;
    }

    private static String ago(Instant time, Instant now) {
        Duration duration = Duration.between(time, now);
        if (duration.toDays() > 0) {
            return duration.toDays() + " d ago";
        }
        if (duration.toHours() > 0) {
            return duration.toHours() + " h ago";
        }
        return Math.max(0, duration.toMinutes()) + " min ago";
    }
}
