package io.github.jopojp.uplink.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigLoaderTest {
    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("uplink.json");
    }

    private void write(String json) throws IOException {
        Files.writeString(file(), json, StandardCharsets.UTF_8);
    }

    private JsonObject readBack() throws IOException {
        return JsonParser.parseString(Files.readString(file())).getAsJsonObject();
    }

    @Test
    void missingFileWritesDefaults() throws IOException {
        ConfigLoader.Result result = ConfigLoader.standard().load(file());

        assertEquals(UplinkConfig.defaults(), result.config());
        assertTrue(result.problems().isEmpty());
        assertTrue(result.written());
        JsonObject json = readBack();
        assertEquals(UplinkConfig.SCHEMA_VERSION, json.get("schemaVersion").getAsInt());
        assertEquals(25580, json.getAsJsonObject("web").get("port").getAsInt());
        assertEquals("127.0.0.1", json.getAsJsonObject("web").get("bind").getAsString());
    }

    @Test
    void createsMissingParentDirectory() {
        Path nested = dir.resolve("config").resolve("uplink.json");

        ConfigLoader.Result result = ConfigLoader.standard().load(nested);

        assertTrue(result.written());
        assertTrue(Files.exists(nested));
    }

    @Test
    void readsValidFileWithoutRewritingIt() throws IOException {
        String json = "{\"schemaVersion\":1,\"web\":{\"enabled\":false,\"bind\":\"0.0.0.0\",\"port\":8080}}";
        write(json);

        ConfigLoader.Result result = ConfigLoader.standard().load(file());

        assertEquals(
                new UplinkConfig.Web(false, "0.0.0.0", 8080), result.config().web());
        assertTrue(result.problems().isEmpty());
        assertFalse(result.written());
        assertEquals(json, Files.readString(file()));
    }

    @Test
    void missingSettingsUseDefaults() throws IOException {
        write("{\"schemaVersion\":1,\"web\":{\"port\":8080}}");

        ConfigLoader.Result result = ConfigLoader.standard().load(file());

        assertEquals(
                new UplinkConfig.Web(true, "127.0.0.1", 8080), result.config().web());
        assertTrue(result.problems().isEmpty());
    }

    @Test
    void invalidJsonKeepsTheFileAndUsesDefaults() throws IOException {
        write("{ not json");

        ConfigLoader.Result result = ConfigLoader.standard().load(file());

        assertEquals(UplinkConfig.defaults(), result.config());
        assertEquals(1, result.problems().size());
        assertFalse(result.written());
        assertEquals("{ not json", Files.readString(file()));
    }

    @Test
    void invalidValuesFallBackPerSetting() throws IOException {
        write("{\"schemaVersion\":1,\"web\":{\"enabled\":\"yes\",\"bind\":\"\",\"port\":70000}}");

        ConfigLoader.Result result = ConfigLoader.standard().load(file());

        assertEquals(UplinkConfig.defaults().web(), result.config().web());
        assertEquals(3, result.problems().size());
        assertTrue(result.problems().stream().anyMatch(p -> p.contains("web.port")));
        assertFalse(result.written());
    }

    @Test
    void reportsUnknownSettings() throws IOException {
        write("{\"schemaVersion\":1,\"web\":{\"prot\":8080},\"extra\":true}");

        ConfigLoader.Result result = ConfigLoader.standard().load(file());

        assertEquals(UplinkConfig.defaults(), result.config());
        assertEquals(List.of("Unknown setting 'extra'", "Unknown setting 'web.prot'"), result.problems());
    }

    @Test
    void missingSchemaVersionIsReportedAndTreatedAsCurrent() throws IOException {
        write("{\"web\":{\"port\":8080}}");

        ConfigLoader.Result result = ConfigLoader.standard().load(file());

        assertEquals(8080, result.config().web().port());
        assertEquals(1, result.problems().size());
    }

    @Test
    void newerSchemaVersionIsNotTouched() throws IOException {
        String json = "{\"schemaVersion\":99,\"web\":{\"port\":8080}}";
        write(json);

        ConfigLoader.Result result = ConfigLoader.standard().load(file());

        assertEquals(UplinkConfig.defaults(), result.config());
        assertEquals(1, result.problems().size());
        assertFalse(result.written());
        assertEquals(json, Files.readString(file()));
    }

    @Test
    void migratesOlderSchemaAndKeepsBackup() throws IOException {
        // Pretend version 1 had "webPort" at the top level and version 2 moved it to web.port.
        ConfigMigrations migrations = new ConfigMigrations(List.of(json -> {
            JsonObject web = new JsonObject();
            web.add("port", json.remove("webPort"));
            json.add("web", web);
            return json;
        }));
        ConfigLoader loader = new ConfigLoader(migrations);
        String old = "{\"schemaVersion\":1,\"webPort\":8080}";
        write(old);

        ConfigLoader.Result result = loader.load(file());

        assertEquals(8080, result.config().web().port());
        assertTrue(result.problems().isEmpty());
        assertTrue(result.written());
        assertEquals(2, readBack().get("schemaVersion").getAsInt());
        assertEquals(old, Files.readString(dir.resolve("uplink.json.v1.bak")));
    }
}
