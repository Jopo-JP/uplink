package io.github.jopojp.uplink.core.config;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Ordered schema migrations. Step {@code i} turns schema version {@code i + 1} into {@code i + 2},
 * so the current version is {@code steps.size() + 1}.
 */
public final class ConfigMigrations {
    private final List<UnaryOperator<JsonObject>> steps;

    public ConfigMigrations(List<UnaryOperator<JsonObject>> steps) {
        this.steps = List.copyOf(steps);
    }

    /** The migrations of this build; their count must match {@link UplinkConfig#SCHEMA_VERSION}. */
    public static ConfigMigrations standard() {
        return new ConfigMigrations(List.of());
    }

    public int currentVersion() {
        return steps.size() + 1;
    }

    /** Migrates {@code json} from {@code fromVersion} to {@link #currentVersion()}. */
    public JsonObject migrate(JsonObject json, int fromVersion) {
        if (fromVersion < 1 || fromVersion > currentVersion()) {
            throw new IllegalArgumentException("cannot migrate from schema version " + fromVersion);
        }
        JsonObject result = json.deepCopy();
        for (int version = fromVersion; version < currentVersion(); version++) {
            result = steps.get(version - 1).apply(result);
        }
        result.addProperty("schemaVersion", currentVersion());
        return result;
    }
}
