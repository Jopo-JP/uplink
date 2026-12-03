package io.github.jopojp.uplink.core.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jopojp.uplink.core.http.Access;
import io.github.jopojp.uplink.core.http.Request;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RoleAuthorizerTest {
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000a1e4");
    private static final Request REQUEST = new Request("GET", "/x", Map.of(), new byte[0], "127.0.0.1");

    @TempDir
    Path dir;

    private final OperatorLevels operators = new OperatorLevels();
    private Principal principal;

    private RoleAuthorizer authorizer(AdminGrants grants) {
        return new RoleAuthorizer(operators, grants);
    }

    private Request request() {
        return REQUEST.withPrincipal(Optional.ofNullable(principal));
    }

    private AdminGrants grants() {
        return AdminGrants.load(dir.resolve("admins.json"), Runnable::run);
    }

    @Test
    void anonymousOnlyReachesPublicRoutes() {
        RoleAuthorizer authorizer = authorizer(grants());

        assertTrue(authorizer.permits(Access.PUBLIC, request()));
        assertFalse(authorizer.permits(Access.PLAYER, request()));
        assertFalse(authorizer.permits(Access.ADMIN, request()));
    }

    @Test
    void loggedInPlayerReachesPlayerRoutes() {
        principal = new Principal(ALEX, "Alex");
        RoleAuthorizer authorizer = authorizer(grants());

        assertTrue(authorizer.permits(Access.PLAYER, request()));
        assertFalse(authorizer.permits(Access.ADMIN, request()));
    }

    @Test
    void operatorWithoutGrantIsNoAdmin() {
        principal = new Principal(ALEX, "Alex");
        operators.update(Map.of(ALEX, 4));

        assertFalse(authorizer(grants()).permits(Access.ADMIN, request()));
    }

    @Test
    void grantWithoutOperatorLevelFourIsNoAdmin() {
        principal = new Principal(ALEX, "Alex");
        operators.update(Map.of(ALEX, 3));
        AdminGrants grants = grants();
        grants.grant(ALEX, "Alex", "console", Instant.EPOCH);

        assertFalse(authorizer(grants).permits(Access.ADMIN, request()));
    }

    @Test
    void operatorLevelFourWithGrantIsAdminUntilOpIsRemoved() {
        principal = new Principal(ALEX, "Alex");
        operators.update(Map.of(ALEX, 4));
        AdminGrants grants = grants();
        grants.grant(ALEX, "Alex", "console", Instant.EPOCH);
        RoleAuthorizer authorizer = authorizer(grants);

        assertTrue(authorizer.permits(Access.ADMIN, request()));

        operators.update(Map.of());
        assertFalse(authorizer.permits(Access.ADMIN, request()));
    }
}
