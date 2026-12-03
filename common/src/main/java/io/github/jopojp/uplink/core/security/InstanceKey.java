package io.github.jopojp.uplink.core.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;

/**
 * The 256-bit instance key in {@code config/uplink/instance.key}. It never leaves this object:
 * other code only gets keys derived per {@link KeyPurpose} and the {@link #fingerprint()}.
 *
 * <p>The key lives outside the world, so a copied world carries no usable sessions or tokens.
 */
public final class InstanceKey {
    private static final int LENGTH = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final byte[] SALT = "uplink instance key".getBytes(StandardCharsets.UTF_8);

    private final byte[] pseudoRandomKey;
    private final String fingerprint;

    private InstanceKey(byte[] key) {
        this.pseudoRandomKey = Hkdf.extract(SALT, key);
        byte[] digest = Hkdf.expand(pseudoRandomKey, KeyPurpose.FINGERPRINT.context(), 12);
        this.fingerprint = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    /** A new random key that is not stored anywhere (tests, or before the first write). */
    public static InstanceKey generate() {
        byte[] key = new byte[LENGTH];
        RANDOM.nextBytes(key);
        return new InstanceKey(key);
    }

    public enum Status {
        LOADED,
        CREATED,
        /** The file was unreadable as a key; it was renamed and a new key was created. */
        REPLACED_CORRUPT
    }

    public record LoadResult(InstanceKey key, Status status) {}

    /**
     * Loads the key or creates it with owner-only permissions.
     *
     * @throws IOException if the file cannot be read or written; Uplink then runs without logins
     */
    public static LoadResult loadOrCreate(Path file) throws IOException {
        if (Files.exists(file)) {
            byte[] key = decode(Files.readString(file, StandardCharsets.US_ASCII));
            if (key != null) {
                return new LoadResult(new InstanceKey(key), Status.LOADED);
            }
            Path aside = file.resolveSibling(
                    file.getFileName() + ".corrupt-" + Instant.now().toEpochMilli());
            Files.move(file, aside);
            return new LoadResult(create(file), Status.REPLACED_CORRUPT);
        }
        return new LoadResult(create(file), Status.CREATED);
    }

    /** Key for one purpose (HKDF-Expand with the purpose's context string). */
    public byte[] derive(KeyPurpose purpose) {
        if (purpose == KeyPurpose.FINGERPRINT) {
            throw new IllegalArgumentException("the fingerprint key is internal");
        }
        return Hkdf.expand(pseudoRandomKey, purpose.context(), LENGTH);
    }

    /** Non-secret identifier of this key, stored with credentials to detect a changed key. */
    public String fingerprint() {
        return fingerprint;
    }

    @Override
    public String toString() {
        return "InstanceKey[fingerprint=" + fingerprint + "]";
    }

    private static InstanceKey create(Path file) throws IOException {
        byte[] key = new byte[LENGTH];
        RANDOM.nextBytes(key);
        Path dir = file.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        boolean posix = FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
        FileAttribute<?>[] ownerOnly = posix
                ? new FileAttribute<?>[] {
                    PosixFilePermissions.asFileAttribute(
                            Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE))
                }
                : new FileAttribute<?>[0];
        Path temp = Files.createTempFile(dir, "instance", ".key.tmp", ownerOnly);
        try {
            Files.writeString(temp, Base64.getEncoder().encodeToString(key) + "\n", StandardCharsets.US_ASCII);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file);
            }
        } catch (FileAlreadyExistsException e) {
            // Another process created it first: use that key.
            Files.deleteIfExists(temp);
            byte[] existing = decode(Files.readString(file, StandardCharsets.US_ASCII));
            if (existing == null) {
                throw new IOException("instance key " + file + " is not valid");
            }
            return new InstanceKey(existing);
        } finally {
            Files.deleteIfExists(temp);
        }
        return new InstanceKey(key);
    }

    private static byte[] decode(String text) {
        try {
            byte[] key = Base64.getDecoder().decode(text.strip());
            return key.length == LENGTH ? key : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
