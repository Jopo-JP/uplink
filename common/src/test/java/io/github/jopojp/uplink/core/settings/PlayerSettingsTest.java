package io.github.jopojp.uplink.core.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerSettingsTest {
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000a1e4");
    private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000057e7");

    @TempDir
    Path dir;

    private PlayerSettings load() {
        return PlayerSettings.load(dir.resolve("settings.json"), Runnable::run);
    }

    @Test
    void defaultsUntilChanged() {
        assertEquals(PlayerSettings.Settings.DEFAULTS, load().get(ALEX));
    }

    @Test
    void storesPerPlayerAndSurvivesARestart() {
        PlayerSettings settings = load();
        PlayerSettings.Settings dark = new PlayerSettings.Settings("dark", "dimensions");

        settings.put(ALEX, dark);

        PlayerSettings reloaded = load();
        assertEquals(dark, reloaded.get(ALEX));
        assertEquals(PlayerSettings.Settings.DEFAULTS, reloaded.get(STEVE));
    }

    @Test
    void rejectsUnknownValues() {
        assertThrows(IllegalArgumentException.class, () -> new PlayerSettings.Settings("purple", "overview"));
        assertThrows(IllegalArgumentException.class, () -> new PlayerSettings.Settings("dark", "flux"));
    }

    @Test
    void unreadableOrInvalidEntriesFallBackToDefaults() throws IOException {
        Files.writeString(
                dir.resolve("settings.json"),
                "{\"schemaVersion\":1,\"players\":{\"" + ALEX + "\":{\"theme\":\"purple\",\"startPage\":\"overview\"},"
                        + "\"" + STEVE + "\":{\"theme\":\"light\",\"startPage\":\"server\"}}}");

        PlayerSettings settings = load();

        assertEquals(PlayerSettings.Settings.DEFAULTS, settings.get(ALEX));
        assertEquals(new PlayerSettings.Settings("light", "server"), settings.get(STEVE));
        assertEquals(1, settings.problems().size());
        Files.writeString(dir.resolve("settings.json"), "{ broken");
        assertTrue(load().problems().get(0).contains("Cannot read"));
    }
}
