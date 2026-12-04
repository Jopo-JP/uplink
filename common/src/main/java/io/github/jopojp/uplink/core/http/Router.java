package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Authentication;
import io.github.jopojp.uplink.core.auth.Authenticator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Maps method and exact path to a handler. Every request passes, in this order: the {@link
 * RequestGuard} (Host, CSRF, trusted proxies), the {@link Authenticator} (who is it), and the
 * {@link Authorizer} for the route's declared {@link Access} (default-deny). Only then the handler
 * runs.
 */
public final class Router {
    private static final Logger LOGGER = LoggerFactory.getLogger(Router.class);

    /** @param scope API token scope that also grants access, or null if tokens cannot use it */
    private record Route(Access access, String scope, Handler handler) {}

    /**
     * A registered route, for contract tests and docs.
     *
     * @param scope API token scope that also grants access, or null
     */
    public record RouteInfo(String method, String path, Access access, String scope) {
        public RouteInfo(String method, String path, Access access) {
            this(method, path, access, null);
        }
    }

    private final Authenticator authenticator;
    private final Authorizer authorizer;
    private final RequestGuard guard;
    private final WebUi webUi;
    private final Map<String, Map<String, Route>> routes = new LinkedHashMap<>();

    public Router(Authenticator authenticator, Authorizer authorizer, RequestGuard guard) {
        this(authenticator, authorizer, guard, WebUi.none());
    }

    /** @param webUi served for paths outside {@code /api/} that no route matches */
    public Router(Authenticator authenticator, Authorizer authorizer, RequestGuard guard, WebUi webUi) {
        this.webUi = Objects.requireNonNull(webUi, "webUi");
        this.authenticator = Objects.requireNonNull(authenticator, "authenticator");
        this.authorizer = Objects.requireNonNull(authorizer, "authorizer");
        this.guard = Objects.requireNonNull(guard, "guard");
    }

    public synchronized Router add(String method, String path, Access access, Handler handler) {
        return add(method, path, access, null, handler);
    }

    /**
     * @param scope an API token with this scope may also call the route (e.g. {@code server:read});
     *     null when only the declared {@link Access} applies
     */
    public synchronized Router add(String method, String path, Access access, String scope, Handler handler) {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(handler, "handler");
        Map<String, Route> byMethod = routes.computeIfAbsent(path, p -> new LinkedHashMap<>());
        if (byMethod.putIfAbsent(method, new Route(access, scope, handler)) != null) {
            throw new IllegalStateException("Route already registered: " + method + " " + path);
        }
        return this;
    }

    /** All routes in registration order. */
    public synchronized List<RouteInfo> routes() {
        List<RouteInfo> result = new ArrayList<>();
        routes.forEach((path, byMethod) -> byMethod.forEach(
                (method, route) -> result.add(new RouteInfo(method, path, route.access(), route.scope()))));
        return List.copyOf(result);
    }

    public Response dispatch(Request incoming) {
        RequestGuard.Result checked = guard.check(incoming);
        if (checked.rejection().isPresent()) {
            return checked.rejection().get();
        }
        Request guarded = incoming.withClient(checked.client());
        Authentication authentication = authenticator.authenticate(guarded);
        Request authenticated = guarded.withAuthentication(authentication);
        return route(authenticated, guarded).withCookies(authentication.cookies());
    }

    /**
     * The central check: the route's role via the {@link Authorizer}, or an API token holding the
     * route's scope. A token never counts as a player, so routes without a scope reject tokens.
     */
    private boolean permits(Route route, Request request) {
        boolean tokenAllowed = route.scope() != null
                && request.token()
                        .map(token -> token.scopes().contains(route.scope()))
                        .orElse(false);
        return tokenAllowed || authorizer.permits(route.access(), request);
    }

    /**
     * Matches a route template such as {@code /api/v1/tokens/{id}}: each {@code {name}} segment
     * takes one non-empty path segment.
     */
    static Optional<Map<String, String>> match(String template, String path) {
        if (!template.contains("{")) {
            return Optional.empty();
        }
        String[] expected = template.split("/", -1);
        String[] actual = path.split("/", -1);
        if (expected.length != actual.length) {
            return Optional.empty();
        }
        Map<String, String> params = new LinkedHashMap<>();
        for (int i = 0; i < expected.length; i++) {
            String segment = expected[i];
            if (segment.startsWith("{") && segment.endsWith("}")) {
                if (actual[i].isEmpty()) {
                    return Optional.empty();
                }
                params.put(segment.substring(1, segment.length() - 1), actual[i]);
            } else if (!segment.equals(actual[i])) {
                return Optional.empty();
            }
        }
        return Optional.of(params);
    }

    private Response route(Request routed, Request guarded) {
        Request request = routed;
        Map<String, Route> byMethod = null;
        synchronized (this) {
            Map<String, Route> exact = routes.get(request.path());
            if (exact != null) {
                byMethod = Map.copyOf(exact);
            } else {
                for (Map.Entry<String, Map<String, Route>> candidate : routes.entrySet()) {
                    Optional<Map<String, String>> params = match(candidate.getKey(), request.path());
                    if (params.isPresent()) {
                        byMethod = Map.copyOf(candidate.getValue());
                        request = request.withPathParams(params.get());
                        guarded = guarded.withPathParams(params.get());
                        break;
                    }
                }
            }
        }
        if (byMethod == null) {
            // The web UI is public: the login page must load before anyone is authenticated.
            return webUi.handle(request).orElseGet(() -> Response.problem(404, "Not Found"));
        }
        Route route = byMethod.get(request.method());
        if (route == null) {
            return Response.problem(405, "Method Not Allowed")
                    .withHeader("Allow", String.join(", ", byMethod.keySet()));
        }
        if (!permits(route, request)) {
            return Response.problem(401, "Unauthorized");
        }
        Request recheckable = guarded;
        request = request.withAuthorizationCheck(
                () -> permits(route, recheckable.withAuthentication(authenticator.recheck(recheckable))));
        try {
            return route.handler().handle(request);
        } catch (Exception e) {
            LOGGER.error("Unhandled error for {} {}", request.method(), request.path(), e);
            return Response.problem(500, "Internal Server Error");
        }
    }
}
