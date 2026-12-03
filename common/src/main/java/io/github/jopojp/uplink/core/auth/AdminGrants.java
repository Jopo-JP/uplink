package io.github.jopojp.uplink.core.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Players granted the Uplink admin role with {@code /uplink admin grant}. The grant alone is not
 * enough: an admin also needs operator level 4 (see {@link RoleAuthorizer}).
 *
 * <p>Grants are world data ({@code <world>/uplink/admins.json}). Changes are written on the given
 * executor, never on the calling (server) thread.
 */
public final class AdminGrants {
    private static final Logger LOGGER = LoggerFactory.getLogger(AdminGrants.class);
    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int SCHEMA_VERSION = 1;

    public record Grant(UUID id, String name, String grantedBy, Instant grantedAt) {
        public Grant {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(grantedBy, "grantedBy");
            Objects.requireNonNull(grantedAt, "grantedAt");
        }
    }

    private final Path file;
    private final Executor writer;
    private final Map<UUID, Grant> grants;
    private final List<String> problems;

    private AdminGrants(Path file, Executor writer, Map<UUID, Grant> grants, List<String> problems) {
        this.file = file;
        this.writer = writer;
        this.grants = grants;
        this.problems = List.copyOf(problems);
    }

    /**
     * Reads the grants. An unreadable file grants nothing and is left as it is until the next
     * change.
     */
    public static AdminGrants load(Path file, Executor writer) {
        Map<UUID, Grant> grants = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        if (Files.exists(file)) {
            try {
                JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (JsonElement element : json.getAsJsonArray("admins")) {
                    try {
                        JsonObject entry = element.getAsJsonObject();
                        Grant grant = new Grant(
                                UUID.fromString(entry.get("uuid").getAsString()),
                                entry.get("name").getAsString(),
                                entry.get("grantedBy").getAsString(),
                                Instant.parse(entry.get("grantedAt").getAsString()));
                        grants.put(grant.id(), grant);
                    } catch (RuntimeException e) {
                        problems.add("Skipping invalid admin grant " + element + ": " + e.getMessage());
                    }
                }
            } catch (IOException | JsonParseException | IllegalStateException | NullPointerException e) {
                problems.add("Cannot read " + file + ", no admin grants are active: " + e.getMessage());
            }
        }
        return new AdminGrants(file, writer, grants, problems);
    }

    public synchronized boolean isGranted(UUID player) {
        return grants.containsKey(player);
    }

    public synchronized List<Grant> list() {
        return List.copyOf(grants.values());
    }

    /** Problems found while loading, for the log. */
    public List<String> problems() {
        return problems;
    }

    /** @return false if the player already had the grant */
    public synchronized boolean grant(UUID player, String name, String grantedBy, Instant at) {
        if (grants.containsKey(player)) {
            return false;
        }
        grants.put(player, new Grant(player, name, grantedBy, at));
        save();
        return true;
    }

    /** @return false if the player had no grant */
    public synchronized boolean revoke(UUID player) {
        if (grants.remove(player) == null) {
            return false;
        }
        save();
        return true;
    }

    private void save() {
        String content = GSON.toJson(toJson()) + "\n";
        writer.execute(() -> write(content));
    }

    private JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("schemaVersion", SCHEMA_VERSION);
        JsonArray admins = new JsonArray();
        for (Grant grant : grants.values()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("uuid", grant.id().toString());
            entry.addProperty("name", grant.name());
            entry.addProperty("grantedBy", grant.grantedBy());
            entry.addProperty("grantedAt", grant.grantedAt().toString());
            admins.add(entry);
        }
        json.add("admins", admins);
        return json;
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
            LOGGER.error("Cannot write admin grants to {}: {}", file, e.toString());
        }
    }
}
