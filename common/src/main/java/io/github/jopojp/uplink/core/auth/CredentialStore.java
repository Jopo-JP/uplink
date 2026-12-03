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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Credentials of one world ({@code <world>/uplink/credentials.json}): browser sessions and API
 * tokens, only as HMAC hashes, plus the fingerprint of the instance key they were made with. A
 * changed key deletes both at once. Writes run on the given executor.
 *
 * <p>Until SQLite arrives (M4) this small file is the credential store.
 */
public final class CredentialStore implements CredentialKeyCheck.Store {
    private static final Logger LOGGER = LoggerFactory.getLogger(CredentialStore.class);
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

    /**
     * One API token. {@code id} is public (shown in lists, used to revoke); {@code hash} is the HMAC
     * of the whole token, never the token itself.
     *
     * @param expiresAt null for a token that does not expire
     * @param lastUsedAt null until first use
     */
    public record Token(
            String id,
            String hash,
            String name,
            Set<String> scopes,
            String createdBy,
            Instant createdAt,
            Instant expiresAt,
            Instant lastUsedAt) {
        public Token {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(hash, "hash");
            Objects.requireNonNull(name, "name");
            scopes = Set.copyOf(scopes);
            Objects.requireNonNull(createdBy, "createdBy");
            Objects.requireNonNull(createdAt, "createdAt");
        }

        Token usedAt(Instant time) {
            return new Token(id, hash, name, scopes, createdBy, createdAt, expiresAt, time);
        }
    }

    private final Path file;
    private final Executor writer;
    private final Map<String, Entry> sessions;
    private final Map<String, Token> tokens;
    private final List<String> problems;
    private String fingerprint;

    private CredentialStore(
            Path file,
            Executor writer,
            Map<String, Entry> sessions,
            Map<String, Token> tokens,
            String fingerprint,
            List<String> problems) {
        this.file = file;
        this.writer = writer;
        this.sessions = sessions;
        this.tokens = tokens;
        this.fingerprint = fingerprint;
        this.problems = List.copyOf(problems);
    }

    /** Reads the sessions. An unreadable file starts empty without a fingerprint. */
    public static CredentialStore load(Path file, Executor writer) {
        Map<String, Entry> sessions = new LinkedHashMap<>();
        Map<String, Token> tokens = new LinkedHashMap<>();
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
                JsonArray storedTokens = json.getAsJsonArray("tokens");
                for (JsonElement element : storedTokens == null ? new JsonArray() : storedTokens) {
                    try {
                        JsonObject entry = element.getAsJsonObject();
                        Set<String> scopes = new LinkedHashSet<>();
                        entry.getAsJsonArray("scopes").forEach(scope -> scopes.add(scope.getAsString()));
                        Token token = new Token(
                                entry.get("id").getAsString(),
                                entry.get("hash").getAsString(),
                                entry.get("name").getAsString(),
                                scopes,
                                entry.get("createdBy").getAsString(),
                                Instant.parse(entry.get("createdAt").getAsString()),
                                instantOrNull(entry.get("expiresAt")),
                                instantOrNull(entry.get("lastUsedAt")));
                        tokens.put(token.id(), token);
                    } catch (RuntimeException e) {
                        problems.add("Skipping invalid token entry: " + e.getMessage());
                    }
                }
            } catch (IOException | RuntimeException e) {
                sessions.clear();
                tokens.clear();
                fingerprint = null;
                problems.add("Cannot read " + file + ", starting without sessions and tokens: " + e.getMessage());
            }
        }
        return new CredentialStore(file, writer, sessions, tokens, fingerprint, problems);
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
        tokens.clear();
        fingerprint = newFingerprint;
        save();
    }

    public synchronized boolean isEmpty() {
        return sessions.isEmpty() && tokens.isEmpty();
    }

    synchronized Optional<Token> token(String id) {
        return Optional.ofNullable(tokens.get(id));
    }

    synchronized List<Token> tokens() {
        return List.copyOf(tokens.values());
    }

    synchronized void putToken(Token token) {
        tokens.put(token.id(), token);
        save();
    }

    synchronized boolean removeToken(String id) {
        if (tokens.remove(id) == null) {
            return false;
        }
        save();
        return true;
    }

    /** Records a use; written at most every few minutes per token. */
    synchronized void touchToken(String id, Instant now) {
        Token token = tokens.get(id);
        if (token == null) {
            return;
        }
        boolean write = token.lastUsedAt() == null
                || Duration.between(token.lastUsedAt(), now).compareTo(TOUCH_WRITE_INTERVAL) >= 0;
        tokens.put(id, token.usedAt(now));
        if (write) {
            save();
        }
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
        JsonArray tokenArray = new JsonArray();
        for (Token token : tokens.values()) {
            JsonObject object = new JsonObject();
            object.addProperty("id", token.id());
            object.addProperty("hash", token.hash());
            object.addProperty("name", token.name());
            JsonArray scopes = new JsonArray();
            token.scopes().stream().sorted().forEach(scopes::add);
            object.add("scopes", scopes);
            object.addProperty("createdBy", token.createdBy());
            object.addProperty("createdAt", token.createdAt().toString());
            object.addProperty(
                    "expiresAt",
                    token.expiresAt() == null ? null : token.expiresAt().toString());
            object.addProperty(
                    "lastUsedAt",
                    token.lastUsedAt() == null ? null : token.lastUsedAt().toString());
            tokenArray.add(object);
        }
        json.add("tokens", tokenArray);
        String content = GSON.toJson(json) + "\n";
        writer.execute(() -> write(content));
    }

    private static Instant instantOrNull(JsonElement element) {
        return element == null || element.isJsonNull() ? null : Instant.parse(element.getAsString());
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
