package io.github.jopojp.uplink.core.http;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** An HTTP response, independent of the transport. */
public record Response(int status, String contentType, byte[] body, Map<String, String> headers) {
    // serializeNulls: documented fields are always present; "no value" is an explicit null.
    private static final Gson GSON =
            new GsonBuilder().disableHtmlEscaping().serializeNulls().create();

    public Response {
        headers = Map.copyOf(headers);
    }

    public static Response json(int status, Object value) {
        return new Response(status, "application/json", GSON.toJson(value).getBytes(StandardCharsets.UTF_8), Map.of());
    }

    /** RFC 9457 problem details without a detail message (never leak internals). */
    public static Response problem(int status, String title) {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", "about:blank");
        problem.put("title", title);
        problem.put("status", status);
        return new Response(
                status, "application/problem+json", GSON.toJson(problem).getBytes(StandardCharsets.UTF_8), Map.of());
    }

    public Response withHeader(String name, String value) {
        Map<String, String> copy = new LinkedHashMap<>(headers);
        copy.put(name, value);
        return new Response(status, contentType, body, copy);
    }
}
