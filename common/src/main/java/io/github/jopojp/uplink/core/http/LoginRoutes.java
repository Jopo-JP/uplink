package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.LoginChallenges;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.auth.SessionCookies;
import io.github.jopojp.uplink.core.auth.Sessions;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Login by code. See {@code api/openapi.yaml}, tag {@code session}. */
public final class LoginRoutes {
    /** Identifies a browser's challenge; only sent to the login endpoints. */
    static final String LOGIN_COOKIE = "uplink_login";

    private static final Duration LOGIN_COOKIE_AGE =
            LoginChallenges.CODE_LIFETIME.plus(LoginChallenges.COLLECT_LIFETIME);

    private LoginRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("POST", "/api/v1/login/challenges", Access.PUBLIC, request -> {
            if (services.login().isEmpty() || services.sessions().isEmpty()) {
                return Response.problem(503, "Service Unavailable");
            }
            LoginChallenges.CreateResult result =
                    services.login().get().create(request.client().ip());
            if (result instanceof LoginChallenges.RateLimited limited) {
                long seconds = Math.max(1, limited.retryAfter().toSeconds());
                return Response.problem(429, "Too Many Requests").withHeader("Retry-After", Long.toString(seconds));
            }
            LoginChallenges.Created created = (LoginChallenges.Created) result;
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("code", created.code());
            body.put("command", "/uplink link " + created.code());
            body.put(
                    "expiresAt",
                    created.expiresAt().truncatedTo(ChronoUnit.SECONDS).toString());
            body.put("expiresInSeconds", LoginChallenges.CODE_LIFETIME.toSeconds());
            return Response.json(201, body)
                    .withCookies(List.of(loginCookie(
                            created.secret(), LOGIN_COOKIE_AGE, request.client().https())));
        });

        router.add("POST", "/api/v1/login/session", Access.PUBLIC, request -> {
            if (services.login().isEmpty() || services.sessions().isEmpty()) {
                return Response.problem(503, "Service Unavailable");
            }
            boolean secure = request.client().https();
            Optional<String> secret = readCookie(request.headers().get("cookie"));
            LoginChallenges.PollResult result =
                    secret.map(services.login().get()::poll).orElse(new LoginChallenges.Gone());
            if (result instanceof LoginChallenges.Pending pending) {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("status", "pending");
                body.put(
                        "expiresAt",
                        pending.expiresAt().truncatedTo(ChronoUnit.SECONDS).toString());
                return Response.json(202, body);
            }
            List<String> clearLogin = List.of(loginCookie("", Duration.ZERO, secure));
            if (result instanceof LoginChallenges.Linked linked) {
                Principal principal = linked.principal();
                boolean admin = services.isAdmin().test(principal);
                String session = services.sessions().get().issue(principal, admin);
                Map<String, Object> player = new LinkedHashMap<>();
                player.put("id", principal.id().toString());
                player.put("name", principal.name());
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("player", player);
                body.put("role", admin ? "admin" : "player");
                return Response.json(200, body)
                        .withCookies(List.of(SessionCookies.session(session, Sessions.ABSOLUTE_LIFETIME, secure)))
                        .withCookies(clearLogin);
            }
            return Response.problem(410, "Gone").withCookies(clearLogin);
        });
    }

    private static String loginCookie(String value, Duration maxAge, boolean secure) {
        return LOGIN_COOKIE + "=" + value + "; Path=/api/v1/login; Max-Age=" + maxAge.toSeconds()
                + "; HttpOnly; SameSite=Strict" + (secure ? "; Secure" : "");
    }

    private static Optional<String> readCookie(String header) {
        if (header == null) {
            return Optional.empty();
        }
        for (String part : header.split(";")) {
            String trimmed = part.strip();
            if (trimmed.startsWith(LOGIN_COOKIE + "=") && trimmed.length() > LOGIN_COOKIE.length() + 1) {
                return Optional.of(trimmed.substring(LOGIN_COOKIE.length() + 1));
            }
        }
        return Optional.empty();
    }
}
