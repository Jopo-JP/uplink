package io.github.jopojp.uplink.core.auth;

import io.github.jopojp.uplink.core.http.Access;
import io.github.jopojp.uplink.core.http.Authorizer;
import io.github.jopojp.uplink.core.http.Request;
import java.util.Objects;
import java.util.Optional;

/**
 * The central authorization check (default-deny):
 *
 * <ul>
 *   <li>{@link Access#PUBLIC}: everyone.
 *   <li>{@link Access#PLAYER}: an authenticated player.
 *   <li>{@link Access#ADMIN}: an authenticated player with operator level 4 <b>and</b> an admin
 *       grant. Losing either removes admin access on the next request.
 * </ul>
 */
public final class RoleAuthorizer implements Authorizer {
    static final int ADMIN_OPERATOR_LEVEL = 4;

    private final Authenticator authenticator;
    private final OperatorLevels operators;
    private final AdminGrants grants;

    public RoleAuthorizer(Authenticator authenticator, OperatorLevels operators, AdminGrants grants) {
        this.authenticator = Objects.requireNonNull(authenticator, "authenticator");
        this.operators = Objects.requireNonNull(operators, "operators");
        this.grants = Objects.requireNonNull(grants, "grants");
    }

    @Override
    public boolean permits(Access access, Request request) {
        if (access == Access.PUBLIC) {
            return true;
        }
        Optional<Principal> principal = authenticator.authenticate(request);
        if (principal.isEmpty()) {
            return false;
        }
        return switch (access) {
            case PLAYER -> true;
            case ADMIN -> isAdmin(principal.get());
            case PUBLIC -> true;
        };
    }

    public boolean isAdmin(Principal principal) {
        return operators.level(principal.id()) >= ADMIN_OPERATOR_LEVEL && grants.isGranted(principal.id());
    }
}
