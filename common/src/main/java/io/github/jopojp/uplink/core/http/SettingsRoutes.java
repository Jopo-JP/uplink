package io.github.jopojp.uplink.core.http;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.jopojp.uplink.core.auth.Principal;
import io.github.jopojp.uplink.core.settings.PlayerSettings;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** The calling player's own settings. See {@code api/openapi.yaml}, {@code /api/v1/me/settings}. */
public final class SettingsRoutes {
    private static final Set<String> FIELDS = Set.of("theme", "startPage");

    private SettingsRoutes() {}

    public static void register(Router router, ApiServices services) {
        router.add("GET", "/api/v1/me/settings", Access.PLAYER, request -> {
            Principal player = request.principal().orElseThrow();
            return Response.json(200, body(services.settings().get(player.id())));
        });
        router.add("PUT", "/api/v1/me/settings", Access.PLAYER, request -> {
            Principal player = request.principal().orElseThrow();
            PlayerSettings.Settings settings;
            try {
                JsonObject json = JsonParser.parseString(new String(request.body(), StandardCharsets.UTF_8))
                        .getAsJsonObject();
                if (!FIELDS.containsAll(json.keySet())) {
                    return Response.problem(400, "Bad Request");
                }
                settings = new PlayerSettings.Settings(
                        json.get("theme").getAsString(), json.get("startPage").getAsString());
            } catch (JsonParseException
                    | IllegalArgumentException
                    | IllegalStateException
                    | NullPointerException
                    | UnsupportedOperationException e) {
                return Response.problem(400, "Bad Request");
            }
            services.settings().put(player.id(), settings);
            return Response.json(200, body(settings));
        });
    }

    private static Map<String, Object> body(PlayerSettings.Settings settings) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("theme", settings.theme());
        body.put("startPage", settings.startPage());
        return body;
    }
}
