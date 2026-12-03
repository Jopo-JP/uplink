package io.github.jopojp.uplink.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SettingsTest {
    @Test
    void everyWrittenSettingIsDescribed() {
        Set<String> written = new TreeSet<>();
        collect("", ConfigLoader.toJson(UplinkConfig.defaults(), UplinkConfig.SCHEMA_VERSION), written);
        written.remove("schemaVersion");

        Set<String> described =
                Settings.ALL.stream().map(Settings.Setting::path).collect(Collectors.toCollection(TreeSet::new));

        assertEquals(written, described);
    }

    private static void collect(String prefix, JsonObject json, Set<String> paths) {
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            String path = prefix + entry.getKey();
            if (entry.getValue().isJsonObject()) {
                collect(path + ".", entry.getValue().getAsJsonObject(), paths);
            } else {
                paths.add(path);
            }
        }
    }
}
