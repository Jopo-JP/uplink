package io.github.jopojp.uplink.core.http;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.jopojp.uplink.core.auth.ApiTokens;
import io.github.jopojp.uplink.core.auth.CredentialStore;
import io.github.jopojp.uplink.core.auth.Principal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** API token management for admins. See {@code api/openapi.yaml}, tag {@code tokens}. */
public final class TokenRoutes {
    private static final Logger LOGGER = LoggerFactory.getLogger(TokenRoutes.class);

    private TokenRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/tokens", Access.ADMIN, request -> {
            if (services.tokens().isEmpty()) {
                return Response.problem(503, "Service Unavailable");
            }
            List<Map<String, Object>> tokens = services.tokens().get().list().stream()
                    .sorted(Comparator.comparing(CredentialStore.Token::createdAt))
                    .map(TokenRoutes::info)
                    .toList();
            return Response.json(200, Map.of("tokens", tokens));
        });

        router.add("POST", "/api/v1/tokens", Access.ADMIN, request -> {
            if (services.tokens().isEmpty()) {
                return Response.problem(503, "Service Unavailable");
            }
            Optional<TokenRequest> parsed = parse(request.body());
            if (parsed.isEmpty()) {
                return Response.problem(400, "Bad Request");
            }
            TokenRequest wanted = parsed.get();
            String createdBy = request.principal().map(Principal::name).orElse("unknown");
            ApiTokens.Created created;
            try {
                created = services.tokens().get().create(wanted.name(), wanted.scopes(), createdBy, wanted.lifetime());
            } catch (IllegalArgumentException e) {
                return Response.problem(400, "Bad Request");
            }
            LOGGER.info(
                    "API token {} ({}) created by {} in the web UI with scopes {}",
                    created.info().id(),
                    created.info().name(),
                    createdBy,
                    created.info().scopes());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("token", created.token());
            body.put("info", info(created.info()));
            return Response.json(201, body);
        });

        router.add("DELETE", "/api/v1/tokens/{id}", Access.ADMIN, request -> {
            if (services.tokens().isEmpty()) {
                return Response.problem(503, "Service Unavailable");
            }
            String id = request.pathParams().get("id");
            if (!services.tokens().get().revoke(id)) {
                return Response.problem(404, "Not Found");
            }
            LOGGER.info(
                    "API token {} revoked by {} in the web UI",
                    id,
                    request.principal().map(Principal::name).orElse("unknown"));
            return Response.empty(204);
        });
    }

    private record TokenRequest(String name, Set<String> scopes, Optional<Duration> lifetime) {}

    /** Parses the {@code TokenRequest} body; invalid shapes give empty (400). */
    private static Optional<TokenRequest> parse(byte[] body) {
        try {
            JsonObject json = JsonParser.parseString(new String(body, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            String name = json.get("name").getAsString();
            Set<String> scopes = new LinkedHashSet<>();
            for (JsonElement scope : json.getAsJsonArray("scopes")) {
                scopes.add(scope.getAsString());
            }
            JsonElement days = json.get("expiresInDays");
            Optional<Duration> lifetime = Optional.empty();
            if (days != null && !days.isJsonNull()) {
                int value = days.getAsInt();
                if (value < 1 || value > 3650) {
                    return Optional.empty();
                }
                lifetime = Optional.of(Duration.ofDays(value));
            }
            return Optional.of(new TokenRequest(name, scopes, lifetime));
        } catch (JsonParseException | IllegalStateException | NullPointerException | UnsupportedOperationException e) {
            return Optional.empty();
        }
    }

    private static Map<String, Object> info(CredentialStore.Token token) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("id", token.id());
        info.put("name", token.name());
        info.put("scopes", token.scopes().stream().sorted().toList());
        info.put("createdBy", token.createdBy());
        info.put("createdAt", time(token.createdAt()));
        info.put("expiresAt", token.expiresAt() == null ? null : time(token.expiresAt()));
        info.put("lastUsedAt", token.lastUsedAt() == null ? null : time(token.lastUsedAt()));
        return info;
    }

    private static String time(Instant instant) {
        return instant.truncatedTo(ChronoUnit.SECONDS).toString();
    }
}
