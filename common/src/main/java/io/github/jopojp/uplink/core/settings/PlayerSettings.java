package io.github.jopojp.uplink.core.settings;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Personal settings per player, stored in the world ({@code <world>/uplink/settings.json}) so they
 * move with it. Each player only reads and changes their own. Writes run on the given executor.
 */
public final class PlayerSettings {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlayerSettings.class);
    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int SCHEMA_VERSION = 1;

    /**
     * @param theme {@code system}, {@code light} or {@code dark}
     * @param startPage {@code overview}, {@code players}, {@code dimensions} or {@code server}
     */
    public record Settings(String theme, String startPage) {
        public static final Set<String> THEMES = Set.of("system", "light", "dark");
        public static final Set<String> START_PAGES = Set.of("overview", "players", "dimensions", "server");
        public static final Settings DEFAULTS = new Settings("system", "overview");

        public Settings {
            if (!THEMES.contains(theme)) {
                throw new IllegalArgumentException("unknown theme: " + theme);
            }
            if (!START_PAGES.contains(startPage)) {
                throw new IllegalArgumentException("unknown start page: " + startPage);
            }
        }
    }

    private final Path file;
    private final Executor writer;
    private final Map<UUID, Settings> players;
    private final List<String> problems;

    private PlayerSettings(Path file, Executor writer, Map<UUID, Settings> players, List<String> problems) {
        this.file = file;
        this.writer = writer;
        this.players = players;
        this.problems = List.copyOf(problems);
    }

    public static PlayerSettings load(Path file, Executor writer) {
        Map<UUID, Settings> players = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        if (Files.exists(file)) {
            try {
                JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                        .getAsJsonObject()
                        .getAsJsonObject("players");
                for (Map.Entry<String, com.google.gson.JsonElement> entry : json.entrySet()) {
                    try {
                        JsonObject value = entry.getValue().getAsJsonObject();
                        players.put(
                                UUID.fromString(entry.getKey()),
                                new Settings(
                                        value.get("theme").getAsString(),
                                        value.get("startPage").getAsString()));
                    } catch (RuntimeException e) {
                        problems.add("Skipping invalid settings for " + entry.getKey() + ": " + e.getMessage());
                    }
                }
            } catch (IOException | RuntimeException e) {
                players.clear();
                problems.add("Cannot read " + file + ", using defaults: " + e.getMessage());
            }
        }
        return new PlayerSettings(file, writer, players, problems);
    }

    public List<String> problems() {
        return problems;
    }

    public synchronized Settings get(UUID player) {
        return players.getOrDefault(player, Settings.DEFAULTS);
    }

    public synchronized void put(UUID player, Settings settings) {
        players.put(player, Objects.requireNonNull(settings, "settings"));
        JsonObject all = new JsonObject();
        players.forEach((id, value) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("theme", value.theme());
            entry.addProperty("startPage", value.startPage());
            all.add(id.toString(), entry);
        });
        JsonObject json = new JsonObject();
        json.addProperty("schemaVersion", SCHEMA_VERSION);
        json.add("players", all);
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
            LOGGER.error("Cannot write personal settings to {}: {}", file, e.toString());
        }
    }
}
