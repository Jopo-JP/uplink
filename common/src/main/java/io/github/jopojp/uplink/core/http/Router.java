package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.Authentication;
import io.github.jopojp.uplink.core.auth.Authenticator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    private record Route(Access access, Handler handler) {}

    /** A registered route, for contract tests and docs. */
    public record RouteInfo(String method, String path, Access access) {}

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
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(handler, "handler");
        Map<String, Route> byMethod = routes.computeIfAbsent(path, p -> new LinkedHashMap<>());
        if (byMethod.putIfAbsent(method, new Route(access, handler)) != null) {
            throw new IllegalStateException("Route already registered: " + method + " " + path);
        }
        return this;
    }

    /** All routes in registration order. */
    public synchronized List<RouteInfo> routes() {
        List<RouteInfo> result = new ArrayList<>();
        routes.forEach((path, byMethod) ->
                byMethod.forEach((method, route) -> result.add(new RouteInfo(method, path, route.access()))));
        return List.copyOf(result);
    }

    public Response dispatch(Request incoming) {
        RequestGuard.Result checked = guard.check(incoming);
        if (checked.rejection().isPresent()) {
            return checked.rejection().get();
        }
        Request guarded = incoming.withClient(checked.client());
        Authentication authentication = authenticator.authenticate(guarded);
        Request authenticated = guarded.withPrincipal(authentication.principal());
        return route(authenticated, guarded).withCookies(authentication.cookies());
    }

    private Response route(Request routed, Request guarded) {
        Request request = routed;
        Map<String, Route> byMethod;
        synchronized (this) {
            byMethod = routes.get(request.path());
            byMethod = byMethod == null ? null : Map.copyOf(byMethod);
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
        if (!authorizer.permits(route.access(), request)) {
            return Response.problem(401, "Unauthorized");
        }
        Access access = route.access();
        request = request.withAuthorizationCheck(
                () -> authorizer.permits(access, guarded.withPrincipal(authenticator.recheck(guarded))));
        try {
            return route.handler().handle(request);
        } catch (Exception e) {
            LOGGER.error("Unhandled error for {} {}", request.method(), request.path(), e);
            return Response.problem(500, "Internal Server Error");
        }
    }
}
