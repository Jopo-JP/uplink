package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.ApiTokens;
import io.github.jopojp.uplink.core.auth.LoginChallenges;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.Sessions;
import io.github.jopojp.uplink.core.history.HistoryQueries;
import io.github.jopojp.uplink.core.integration.IntegrationStatus;
import io.github.jopojp.uplink.core.integration.flux.FluxState;
import io.github.jopojp.uplink.core.metrics.TickStats;
import io.github.jopojp.uplink.core.server.ServerFacts;
import io.github.jopojp.uplink.core.server.WorldState;
import io.github.jopojp.uplink.core.settings.PlayerSettings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * What the API routes read from the running server.
 *
 * @param sessions empty when logins are unavailable (no instance key)
 * @param login login codes; empty when logins are unavailable
 * @param tokens API tokens; empty when logins are unavailable
 * @param isAdmin the current admin check (operator level 4 and grant)
 * @param events open event streams
 * @param settings personal settings per player
 * @param facts versions, loader, start time and mods of the running server
 * @param world players and dimensions, sampled on the server thread
 * @param history history reads; empty when the history is off in the config
 * @param integrations the current state of each integration
 * @param flux the latest Flux networks (empty without the Flux integration)
 */
public record ApiServices(
        ServerFacts facts,
        TickStats tickStats,
        WorldState world,
        Optional<Sessions> sessions,
        Optional<LoginChallenges> login,
        Optional<ApiTokens> tokens,
        Predicate<Principal> isAdmin,
        EventHub events,
        PlayerSettings settings,
        Optional<HistoryQueries> history,
        Supplier<List<IntegrationStatus>> integrations,
        FluxState flux) {
    public ApiServices {
        Objects.requireNonNull(facts, "facts");
        Objects.requireNonNull(tickStats, "tickStats");
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(sessions, "sessions");
        Objects.requireNonNull(login, "login");
        Objects.requireNonNull(tokens, "tokens");
        Objects.requireNonNull(isAdmin, "isAdmin");
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(integrations, "integrations");
        Objects.requireNonNull(flux, "flux");
    }
}
