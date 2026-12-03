package io.github.jopojp.uplink.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.auth.WorldAccess;
import io.github.jopojp.uplink.core.auth.ApiTokens;
import io.github.jopojp.uplink.core.auth.CredentialStore;
import io.github.jopojp.uplink.core.auth.Scopes;
import io.github.jopojp.uplink.core.command.CommandAccess;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /uplink token create|list|revoke} for admins. A new token is shown once and only to the
 * player who created it: the server console writes its output to the log, so it cannot create
 * tokens.
 */
final class TokenCommand {
    private TokenCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("token")
                .requires(UplinkCommand.requires(CommandAccess.ADMIN))
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(context -> create(context, Scopes.SERVER_READ))
                                .then(Commands.argument("scopes", StringArgumentType.word())
                                        .executes(context ->
                                                create(context, StringArgumentType.getString(context, "scopes"))))))
                .then(Commands.literal("list").executes(TokenCommand::list))
                .then(Commands.literal("revoke")
                        .then(Commands.argument("id", StringArgumentType.word()).executes(TokenCommand::revoke)));
    }

    private static int create(CommandContext<CommandSourceStack> context, String scopeList) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal(
                    "Create API tokens in game: the console writes its output to the server log, and tokens must never appear there"));
            return 0;
        }
        Optional<ApiTokens> tokens = tokens(source);
        if (tokens.isEmpty()) {
            return 0;
        }
        Set<String> scopes = new LinkedHashSet<>(Arrays.asList(scopeList.split(",")));
        String name = StringArgumentType.getString(context, "name");
        ApiTokens.Created created;
        try {
            created = tokens.get().create(name, scopes, player.getGameProfile().getName(), Optional.empty());
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.literal("Cannot create token: " + e.getMessage()));
            return 0;
        }
        UplinkMod.LOGGER.info(
                "API token {} ({}) created by {} with scopes {}",
                created.info().id(),
                name,
                player.getGameProfile().getName(),
                created.info().scopes());
        Component token = Component.literal(created.token())
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, created.token()))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to copy"))));
        source.sendSuccess(
                () -> Component.literal("API token '" + name + "' (" + created.info().id() + "), shown only now: ")
                        .append(token),
                false);
        source.sendSuccess(() -> Component.literal("Use it as: Authorization: Bearer <token>"), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Optional<ApiTokens> tokens = tokens(source);
        if (tokens.isEmpty()) {
            return 0;
        }
        List<CredentialStore.Token> all = tokens.get().list();
        if (all.isEmpty()) {
            source.sendSuccess(() -> Component.literal("No API tokens"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.literal("API tokens (" + all.size() + "):"), false);
        for (CredentialStore.Token token : all) {
            String line = "- " + token.id() + " " + token.name() + " " + token.scopes() + ", by " + token.createdBy()
                    + (token.lastUsedAt() == null ? ", never used" : ", last used " + token.lastUsedAt());
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return all.size();
    }

    private static int revoke(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Optional<ApiTokens> tokens = tokens(source);
        if (tokens.isEmpty()) {
            return 0;
        }
        String id = StringArgumentType.getString(context, "id");
        if (!tokens.get().revoke(id)) {
            source.sendFailure(Component.literal("No API token with id " + id));
            return 0;
        }
        UplinkMod.LOGGER.info("API token {} revoked by {}", id, source.getTextName());
        source.sendSuccess(() -> Component.literal("Revoked API token " + id), true);
        return 1;
    }

    private static Optional<ApiTokens> tokens(CommandSourceStack source) {
        Optional<ApiTokens> tokens = UplinkMod.worldAccess().flatMap(WorldAccess::tokens);
        if (tokens.isEmpty()) {
            source.sendFailure(Component.literal("API tokens are not available (see the server log)"));
        }
        return tokens;
    }
}
