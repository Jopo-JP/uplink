package io.github.jopojp.uplink.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.auth.AdminAccess;
import io.github.jopojp.uplink.core.auth.AdminGrants;
import io.github.jopojp.uplink.core.command.CommandAccess;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;

/**
 * {@code /uplink admin grant|revoke|list}. The admin role in the web UI needs operator level 4 and
 * a grant; this command manages the grants. Grant changes are announced to operators and logged.
 */
final class AdminCommand {
    private static final int ADMIN_OPERATOR_LEVEL = 4;

    private AdminCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("admin")
                .requires(UplinkCommand.requires(CommandAccess.ADMIN))
                .then(Commands.literal("grant")
                        .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .executes(AdminCommand::grant)))
                .then(Commands.literal("revoke")
                        .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                .executes(AdminCommand::revoke)))
                .then(Commands.literal("list").executes(AdminCommand::list));
    }

    private static int grant(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(context, "players");
        CommandSourceStack source = context.getSource();
        Optional<AdminAccess> access = running(source);
        if (access.isEmpty()) {
            return 0;
        }
        int changed = 0;
        for (GameProfile profile : profiles) {
            if (access.get().grants().grant(profile.getId(), profile.getName(), source.getTextName(), Instant.now())) {
                changed++;
                UplinkMod.LOGGER.info("Admin role granted to {} by {}", profile.getName(), source.getTextName());
                source.sendSuccess(() -> Component.literal("Granted the Uplink admin role to " + profile.getName()), true);
                if (source.getServer().getProfilePermissions(profile) < ADMIN_OPERATOR_LEVEL) {
                    source.sendSuccess(
                            () -> Component.literal(profile.getName()
                                    + " also needs operator level 4 before the admin role takes effect"),
                            false);
                }
            } else {
                source.sendFailure(Component.literal(profile.getName() + " already has the Uplink admin role"));
            }
        }
        access.get().refresh(source.getServer());
        return changed;
    }

    private static int revoke(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(context, "players");
        CommandSourceStack source = context.getSource();
        Optional<AdminAccess> access = running(source);
        if (access.isEmpty()) {
            return 0;
        }
        int changed = 0;
        for (GameProfile profile : profiles) {
            if (access.get().grants().revoke(profile.getId())) {
                changed++;
                UplinkMod.LOGGER.info("Admin role revoked from {} by {}", profile.getName(), source.getTextName());
                source.sendSuccess(
                        () -> Component.literal("Revoked the Uplink admin role from " + profile.getName()), true);
            } else {
                source.sendFailure(Component.literal(profile.getName() + " does not have the Uplink admin role"));
            }
        }
        access.get().refresh(source.getServer());
        return changed;
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Optional<AdminAccess> access = running(source);
        if (access.isEmpty()) {
            return 0;
        }
        List<AdminGrants.Grant> grants = access.get().grants().list();
        if (grants.isEmpty()) {
            source.sendSuccess(() -> Component.literal("No player has the Uplink admin role"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Uplink admins (" + grants.size() + "):"), false);
        for (AdminGrants.Grant grant : grants) {
            boolean effective = access.get().operators().level(grant.id()) >= ADMIN_OPERATOR_LEVEL;
            String line = "- " + grant.name() + " (granted by " + grant.grantedBy() + ")"
                    + (effective ? "" : " - inactive: needs operator level 4");
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return grants.size();
    }

    private static Optional<AdminAccess> running(CommandSourceStack source) {
        Optional<AdminAccess> access = UplinkMod.adminAccess();
        if (access.isEmpty()) {
            source.sendFailure(Component.literal("Uplink is not running on this server"));
        }
        return access;
    }
}
