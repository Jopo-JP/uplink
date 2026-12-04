package io.github.jopojp.uplink.core.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.github.jopojp.uplink.core.http.TrustedProxies;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reads {@code config/uplink.json}.
 *
 * <ul>
 *   <li>Missing file: defaults are used and written.
 *   <li>Unreadable or invalid JSON, or a newer schema version: defaults are used and the file is
 *       left untouched.
 *   <li>Invalid single values: that setting falls back to its default, the file is left untouched.
 *   <li>Older schema version: migrated, the original is kept as {@code uplink.json.v<N>.bak}.
 * </ul>
 *
 * Problems are returned, not thrown, so the server always starts.
 */
public final class ConfigLoader {
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .serializeNulls()
            .create();
    private static final Set<String> TOP_LEVEL = Set.of("schemaVersion", "web", "history");
    private static final Set<String> HISTORY = Set.of("enabled", "maxSizeMb");
    private static final Set<String> WEB = Set.of("enabled", "bind", "port", "publicUrl", "trustedProxies");

    private final ConfigMigrations migrations;

    public ConfigLoader(ConfigMigrations migrations) {
        this.migrations = Objects.requireNonNull(migrations, "migrations");
    }

    public static ConfigLoader standard() {
        ConfigMigrations migrations = ConfigMigrations.standard();
        if (migrations.currentVersion() != UplinkConfig.SCHEMA_VERSION) {
            throw new IllegalStateException("UplinkConfig.SCHEMA_VERSION does not match the migrations");
        }
        return new ConfigLoader(migrations);
    }

    /**
     * @param config the settings to use
     * @param problems human-readable messages for the log, empty if the file was fine
     * @param written whether the file was created or rewritten
     */
    public record Result(UplinkConfig config, List<String> problems, boolean written) {
        public Result {
            problems = List.copyOf(problems);
        }
    }

    public Result load(Path file) {
        List<String> problems = new ArrayList<>();
        if (!Files.exists(file)) {
            UplinkConfig config = UplinkConfig.defaults();
            boolean written = write(file, toJson(config, migrations.currentVersion()), problems);
            return new Result(config, problems, written);
        }

        JsonObject json;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                throw new JsonParseException("top level is not a JSON object");
            }
            json = parsed.getAsJsonObject();
        } catch (IOException | JsonParseException e) {
            problems.add("Cannot read " + file + ", using defaults: " + e.getMessage());
            return new Result(UplinkConfig.defaults(), problems, false);
        }

        int version = migrations.currentVersion();
        JsonElement versionElement = json.get("schemaVersion");
        if (versionElement == null) {
            problems.add("Missing 'schemaVersion', assuming " + version);
        } else if (isInt(versionElement) && versionElement.getAsInt() >= 1) {
            version = versionElement.getAsInt();
        } else {
            problems.add("Invalid 'schemaVersion' " + versionElement + ", assuming " + version);
        }

        if (version > migrations.currentVersion()) {
            problems.add("Config schema version " + version + " is newer than this Uplink build supports ("
                    + migrations.currentVersion() + "), using defaults and leaving the file unchanged");
            return new Result(UplinkConfig.defaults(), problems, false);
        }

        boolean written = false;
        if (version < migrations.currentVersion()) {
            JsonObject migrated = migrations.migrate(json, version);
            Path backup = file.resolveSibling(file.getFileName() + ".v" + version + ".bak");
            try {
                Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
                written = write(file, migrated, problems);
            } catch (IOException e) {
                problems.add("Cannot back up " + file + " before migrating: " + e.getMessage());
            }
            json = migrated;
        }

        return new Result(parse(json, problems), problems, written);
    }

    private static UplinkConfig parse(JsonObject json, List<String> problems) {
        unknown("", json, TOP_LEVEL, problems);
        UplinkConfig.Web defaults = UplinkConfig.Web.defaults();
        JsonObject web = section(json, "web", problems);
        unknown("web.", web, WEB, problems);

        boolean enabled = defaults.enabled();
        JsonElement value = web.get("enabled");
        if (value != null) {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
                enabled = value.getAsBoolean();
            } else {
                problems.add(invalid("web.enabled", value, "true or false"));
            }
        }

        String bind = defaults.bind();
        value = web.get("bind");
        if (value != null) {
            if (value.isJsonPrimitive()
                    && value.getAsJsonPrimitive().isString()
                    && !value.getAsString().isBlank()) {
                bind = value.getAsString().strip();
            } else {
                problems.add(invalid("web.bind", value, "an IP address or host name"));
            }
        }

        int port = defaults.port();
        value = web.get("port");
        if (value != null) {
            if (isInt(value) && value.getAsInt() >= 1 && value.getAsInt() <= 65535) {
                port = value.getAsInt();
            } else {
                problems.add(invalid("web.port", value, "a number from 1 to 65535"));
            }
        }

        Optional<URI> publicUrl = defaults.publicUrl();
        value = web.get("publicUrl");
        if (value != null && !value.isJsonNull()) {
            try {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("not a string");
                }
                publicUrl = value.getAsString().isBlank()
                        ? Optional.empty()
                        : Optional.of(PublicUrls.parse(value.getAsString()));
            } catch (IllegalArgumentException e) {
                problems.add(invalid(
                        "web.publicUrl", value, "null or a URL like https://mc.example.com (" + e.getMessage() + ")"));
            }
        }

        List<String> trustedProxies = defaults.trustedProxies();
        value = web.get("trustedProxies");
        if (value != null) {
            try {
                if (!value.isJsonArray()) {
                    throw new IllegalArgumentException("not a list");
                }
                List<String> entries = new ArrayList<>();
                for (JsonElement entry : value.getAsJsonArray()) {
                    if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                        throw new IllegalArgumentException("entries must be strings");
                    }
                    entries.add(entry.getAsString().strip());
                }
                TrustedProxies.parse(entries);
                trustedProxies = entries;
            } catch (IllegalArgumentException e) {
                problems.add(invalid(
                        "web.trustedProxies", value, "a list of IP addresses or CIDR ranges (" + e.getMessage() + ")"));
            }
        }

        JsonObject history = section(json, "history", problems);
        unknown("history.", history, HISTORY, problems);
        boolean historyEnabled = UplinkConfig.History.defaults().enabled();
        value = history.get("enabled");
        if (value != null) {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
                historyEnabled = value.getAsBoolean();
            } else {
                problems.add(invalid("history.enabled", value, "true or false"));
            }
        }
        int maxSizeMb = UplinkConfig.History.defaults().maxSizeMb();
        value = history.get("maxSizeMb");
        if (value != null) {
            if (isInt(value) && value.getAsInt() >= 0) {
                maxSizeMb = value.getAsInt();
            } else {
                problems.add(invalid("history.maxSizeMb", value, "0 (no limit) or a positive number of MiB"));
            }
        }

        return new UplinkConfig(
                new UplinkConfig.Web(enabled, bind, port, publicUrl, trustedProxies),
                new UplinkConfig.History(historyEnabled, maxSizeMb));
    }

    /** The JSON written for {@code config}, in a stable order. */
    static JsonObject toJson(UplinkConfig config, int schemaVersion) {
        JsonObject json = new JsonObject();
        json.addProperty("schemaVersion", schemaVersion);
        JsonObject web = new JsonObject();
        web.addProperty("enabled", config.web().enabled());
        web.addProperty("bind", config.web().bind());
        web.addProperty("port", config.web().port());
        web.addProperty("publicUrl", config.web().publicUrl().map(URI::toString).orElse(null));
        JsonArray proxies = new JsonArray();
        config.web().trustedProxies().forEach(proxies::add);
        web.add("trustedProxies", proxies);
        json.add("web", web);
        JsonObject history = new JsonObject();
        history.addProperty("enabled", config.history().enabled());
        history.addProperty("maxSizeMb", config.history().maxSizeMb());
        json.add("history", history);
        return json;
    }

    private static JsonObject section(JsonObject json, String name, List<String> problems) {
        JsonElement element = json.get(name);
        if (element == null) {
            return new JsonObject();
        }
        if (!element.isJsonObject()) {
            problems.add(invalid(name, element, "an object"));
            return new JsonObject();
        }
        return element.getAsJsonObject();
    }

    private static void unknown(String prefix, JsonObject json, Set<String> known, List<String> problems) {
        json.keySet().stream()
                .filter(key -> !known.contains(key))
                .sorted()
                .forEach(key -> problems.add("Unknown setting '" + prefix + key + "'"));
    }

    private static boolean isInt(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return false;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        double number = primitive.getAsDouble();
        return number == Math.rint(number) && number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE;
    }

    private static String invalid(String path, JsonElement value, String expected) {
        return "Invalid value " + value + " for '" + path + "', expected " + expected + "; using the default";
    }

    private static boolean write(Path file, JsonObject json, List<String> problems) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            Files.createDirectories(parent);
            Path temp = Files.createTempFile(parent, file.getFileName().toString(), ".tmp");
            try {
                Files.writeString(temp, GSON.toJson(json) + "\n", StandardCharsets.UTF_8);
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
            return true;
        } catch (IOException e) {
            problems.add("Cannot write " + file + ": " + e.getMessage());
            return false;
        }
    }
}
