package io.github.jopojp.uplink.core.security;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InstanceKeyTest {
    @TempDir
    Path dir;

    private Path keyFile() {
        return dir.resolve("uplink").resolve("instance.key");
    }

    @Test
    void createsKeyOnFirstLoadAndReusesIt() throws IOException {
        InstanceKey.LoadResult first = InstanceKey.loadOrCreate(keyFile());
        InstanceKey.LoadResult second = InstanceKey.loadOrCreate(keyFile());

        assertEquals(InstanceKey.Status.CREATED, first.status());
        assertEquals(InstanceKey.Status.LOADED, second.status());
        assertEquals(first.key().fingerprint(), second.key().fingerprint());
        assertTrue(Files.exists(keyFile()));
    }

    @Test
    void keyFileIsOwnerOnly() throws IOException {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));

        InstanceKey.loadOrCreate(keyFile());

        assertEquals(
                Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                Files.getPosixFilePermissions(keyFile()));
    }

    @Test
    void differentKeysHaveDifferentFingerprints() {
        InstanceKey a = InstanceKey.generate();
        InstanceKey b = InstanceKey.generate();

        assertNotEquals(a.fingerprint(), b.fingerprint());
    }

    @Test
    void corruptKeyIsMovedAsideAndReplaced() throws IOException {
        Files.createDirectories(keyFile().getParent());
        Files.writeString(keyFile(), "not a key");

        InstanceKey.LoadResult result = InstanceKey.loadOrCreate(keyFile());

        assertEquals(InstanceKey.Status.REPLACED_CORRUPT, result.status());
        assertEquals(
                InstanceKey.Status.LOADED, InstanceKey.loadOrCreate(keyFile()).status());
        try (var files = Files.list(keyFile().getParent())) {
            assertTrue(files.anyMatch(f -> f.getFileName().toString().startsWith("instance.key.corrupt-")));
        }
    }

    @Test
    void derivedKeysDependOnPurpose() {
        InstanceKey key = InstanceKey.generate();

        byte[] session = key.derive(KeyPurpose.SESSION);
        byte[] token = key.derive(KeyPurpose.API_TOKEN);

        assertEquals(32, session.length);
        assertFalse(java.util.Arrays.equals(session, token));
        assertArrayEquals(session, key.derive(KeyPurpose.SESSION));
    }

    @Test
    void toStringDoesNotRevealTheKey() throws IOException {
        InstanceKey key = InstanceKey.loadOrCreate(keyFile()).key();
        String stored = Files.readString(keyFile()).strip();

        assertFalse(key.toString().contains(stored));
        assertTrue(key.toString().contains(key.fingerprint()));
    }
}
