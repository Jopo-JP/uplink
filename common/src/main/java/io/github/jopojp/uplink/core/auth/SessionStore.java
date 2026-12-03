package io.github.jopojp.uplink.core.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.jopojp.uplink.core.security.CredentialKeyCheck;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sessions of one world ({@code <world>/uplink/sessions.json}): only HMAC hashes of session IDs,
 * plus the fingerprint of the instance key they were made with. Writes run on the given executor.
 *
 * <p>Until SQLite arrives (M4) this small file is the credential store.
 */
public final class SessionStore implements CredentialKeyCheck.Store {
    private static final Logger LOGGER = LoggerFactory.getLogger(SessionStore.class);
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .serializeNulls()
            .create();
    private static final int SCHEMA_VERSION = 1;
    /** {@code lastSeenAt} is written at most this often per session; idle expiry tolerates it. */
    private static final Duration TOUCH_WRITE_INTERVAL = Duration.ofMinutes(5);

    /** One session. {@code hash} is the HMAC of the session ID, never the ID itself. */
    public record Entry(String hash, UUID player, String name, Instant createdAt, Instant lastSeenAt, boolean admin) {
        public Entry {
            Objects.requireNonNull(hash, "hash");
            Objects.requireNonNull(player, "player");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(createdAt, "createdAt");
            Objects.requireNonNull(lastSeenAt, "lastSeenAt");
        }

        Entry seenAt(Instant time) {
            return new Entry(hash, player, name, createdAt, time, admin);
        }
    }

    private final Path file;
    private final Executor writer;
    private final Map<String, Entry> sessions;
    private final List<String> problems;
    private String fingerprint;

    private SessionStore(
            Path file, Executor writer, Map<String, Entry> sessions, String fingerprint, List<String> problems) {
        this.file = file;
        this.writer = writer;
        this.sessions = sessions;
        this.fingerprint = fingerprint;
        this.problems = List.copyOf(problems);
    }

    /** Reads the sessions. An unreadable file starts empty without a fingerprint. */
    public static SessionStore load(Path file, Executor writer) {
        Map<String, Entry> sessions = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        String fingerprint = null;
        if (Files.exists(file)) {
            try {
                JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonElement storedFingerprint = json.get("keyFingerprint");
                fingerprint = storedFingerprint == null || storedFingerprint.isJsonNull()
                        ? null
                        : storedFingerprint.getAsString();
                for (JsonElement element : json.getAsJsonArray("sessions")) {
                    try {
                        JsonObject entry = element.getAsJsonObject();
                        Entry session = new Entry(
                                entry.get("hash").getAsString(),
                                UUID.fromString(entry.get("uuid").getAsString()),
                                entry.get("name").getAsString(),
                                Instant.parse(entry.get("createdAt").getAsString()),
                                Instant.parse(entry.get("lastSeenAt").getAsString()),
                                entry.get("admin").getAsBoolean());
                        sessions.put(session.hash(), session);
                    } catch (RuntimeException e) {
                        problems.add("Skipping invalid session entry: " + e.getMessage());
                    }
                }
            } catch (IOException | RuntimeException e) {
                sessions.clear();
                fingerprint = null;
                problems.add("Cannot read " + file + ", starting without sessions: " + e.getMessage());
            }
        }
        return new SessionStore(file, writer, sessions, fingerprint, problems);
    }

    /** Problems found while loading, for the log. */
    public List<String> problems() {
        return problems;
    }

    @Override
    public synchronized Optional<String> keyFingerprint() {
        return Optional.ofNullable(fingerprint);
    }

    @Override
    public synchronized void replaceKeyFingerprint(String newFingerprint) {
        sessions.clear();
        fingerprint = newFingerprint;
        save();
    }

    public synchronized boolean isEmpty() {
        return sessions.isEmpty();
    }

    synchronized Optional<Entry> get(String hash) {
        return Optional.ofNullable(sessions.get(hash));
    }

    /** Adds a session; a player keeps at most {@code maxPerPlayer} sessions (oldest are dropped). */
    synchronized void put(Entry entry, int maxPerPlayer) {
        sessions.put(entry.hash(), entry);
        List<Entry> own = forPlayer(entry.player());
        for (int i = 0; i < own.size() - maxPerPlayer; i++) {
            sessions.remove(own.get(i).hash());
        }
        save();
    }

    synchronized void touch(String hash, Instant now) {
        Entry entry = sessions.get(hash);
        if (entry == null) {
            return;
        }
        boolean write = Duration.between(entry.lastSeenAt(), now).compareTo(TOUCH_WRITE_INTERVAL) >= 0;
        sessions.put(hash, entry.seenAt(now));
        if (write) {
            save();
        }
    }

    synchronized boolean remove(String hash) {
        if (sessions.remove(hash) == null) {
            return false;
        }
        save();
        return true;
    }

    synchronized int removeAll(UUID player) {
        int before = sessions.size();
        sessions.values().removeIf(entry -> entry.player().equals(player));
        int removed = before - sessions.size();
        if (removed > 0) {
            save();
        }
        return removed;
    }

    /** Sessions of a player, oldest first. */
    synchronized List<Entry> forPlayer(UUID player) {
        return sessions.values().stream()
                .filter(entry -> entry.player().equals(player))
                .sorted(Comparator.comparing(Entry::createdAt))
                .toList();
    }

    private void save() {
        JsonObject json = new JsonObject();
        json.addProperty("schemaVersion", SCHEMA_VERSION);
        json.addProperty("keyFingerprint", fingerprint);
        JsonArray array = new JsonArray();
        for (Entry entry : sessions.values()) {
            JsonObject object = new JsonObject();
            object.addProperty("hash", entry.hash());
            object.addProperty("uuid", entry.player().toString());
            object.addProperty("name", entry.name());
            object.addProperty("createdAt", entry.createdAt().toString());
            object.addProperty("lastSeenAt", entry.lastSeenAt().toString());
            object.addProperty("admin", entry.admin());
            array.add(object);
        }
        json.add("sessions", array);
        String content = GSON.toJson(json) + "\n";
        writer.execute(() -> write(content));
    }

    private void write(String content) {
        try {
            Path dir = file.toAbsolutePath().getParent();
            Files.createDirectories(dir);
            Path temp = Files.createTempFile(dir, file.getFileName().toString(), ".tmp");
            try {
                Files.writeString(temp, content, StandardCharsets.UTF_8);
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            LOGGER.error("Cannot write sessions to {}: {}", file, e.toString());
        }
    }
}
