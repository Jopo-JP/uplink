package io.github.jopojp.uplink.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AdminGrantsTest {
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000a1e4");
    private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000057e7");
    private static final Instant NOW = Instant.parse("2026-12-03T20:00:00Z");

    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("uplink").resolve("admins.json");
    }

    /** Writes synchronously so the test can read the file right away. */
    private AdminGrants load() {
        return AdminGrants.load(file(), Runnable::run);
    }

    @Test
    void emptyWithoutFile() {
        AdminGrants grants = load();

        assertFalse(grants.isGranted(ALEX));
        assertTrue(grants.list().isEmpty());
        assertTrue(grants.problems().isEmpty());
    }

    @Test
    void grantIsPersistedAndReloaded() {
        AdminGrants grants = load();

        assertTrue(grants.grant(ALEX, "Alex", "console", NOW));
        assertFalse(grants.grant(ALEX, "Alex", "console", NOW), "second grant changes nothing");

        AdminGrants reloaded = load();
        assertTrue(reloaded.isGranted(ALEX));
        assertEquals(List.of(new AdminGrants.Grant(ALEX, "Alex", "console", NOW)), reloaded.list());
    }

    @Test
    void revokeRemovesTheGrant() {
        AdminGrants grants = load();
        grants.grant(ALEX, "Alex", "console", NOW);
        grants.grant(STEVE, "Steve", "Alex", NOW);

        assertTrue(grants.revoke(ALEX));
        assertFalse(grants.revoke(ALEX));

        AdminGrants reloaded = load();
        assertFalse(reloaded.isGranted(ALEX));
        assertTrue(reloaded.isGranted(STEVE));
    }

    @Test
    void unreadableFileGrantsNothingAndIsKept() throws IOException {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{ broken");

        AdminGrants grants = load();

        assertTrue(grants.list().isEmpty());
        assertEquals(1, grants.problems().size());
        assertEquals("{ broken", Files.readString(file()));
    }

    @Test
    void invalidEntriesAreSkipped() throws IOException {
        Files.createDirectories(file().getParent());
        Files.writeString(
                file(),
                "{\"schemaVersion\":1,\"admins\":[{\"uuid\":\"nope\"},{\"uuid\":\"" + ALEX
                        + "\",\"name\":\"Alex\",\"grantedBy\":\"console\",\"grantedAt\":\"2026-12-03T20:00:00Z\"}]}");

        AdminGrants grants = load();

        assertTrue(grants.isGranted(ALEX));
        assertEquals(1, grants.list().size());
        assertEquals(1, grants.problems().size());
    }
}
