package io.github.jopojp.uplink.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.auth.WorldAccess;
import io.github.jopojp.uplink.core.auth.LoginChallenges;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.command.CommandAccess;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** {@code /uplink link <code>}: logs the browser that shows this code in as the calling player. */
final class LinkCommand {
    private LinkCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("link")
                .requires(UplinkCommand.requires(CommandAccess.EVERYONE))
                .then(Commands.argument("code", StringArgumentType.greedyString()).executes(LinkCommand::link));
    }

    private static int link(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        Optional<LoginChallenges> login = UplinkMod.worldAccess().flatMap(WorldAccess::login);
        if (login.isEmpty()) {
            source.sendFailure(Component.literal("Browser logins are not available (see the server log)"));
            return 0;
        }
        Principal principal = new Principal(player.getUUID(), player.getGameProfile().getName());
        LoginChallenges.LinkResult result =
                login.get().link(StringArgumentType.getString(context, "code"), principal);
        if (result instanceof LoginChallenges.LinkSucceeded) {
            UplinkMod.LOGGER.info("{} logged in a browser with a login code", principal.name());
            source.sendSuccess(
                    () -> Component.literal("Done. The browser showing this code is now logged in as " + principal.name()
                            + ". Only use codes from your own browser; /uplink sessions shows all logged-in browsers."),
                    false);
            return 1;
        }
        if (result instanceof LoginChallenges.LockedOut locked) {
            long minutes = Math.max(1, (locked.retryAfter().toSeconds() + 59) / 60);
            source.sendFailure(Component.literal("Too many login attempts. Try again in " + minutes + " min."));
            return 0;
        }
        source.sendFailure(Component.literal(
                "Unknown or expired code. Codes are valid for 60 seconds; the login page shows a new one."));
        return 0;
    }
}
