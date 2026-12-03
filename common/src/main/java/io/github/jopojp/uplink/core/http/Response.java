package io.github.jopojp.uplink.core.http;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * An HTTP response, independent of the transport.
 *
 * @param contentType media type of the body, or null for an empty body
 * @param cookies values for {@code Set-Cookie} headers
 * @param stream for an event stream: receives the open connection instead of {@code body}; else null
 */
public record Response(
        int status,
        String contentType,
        byte[] body,
        Map<String, String> headers,
        List<String> cookies,
        Consumer<EventSink> stream) {
    // serializeNulls: documented fields are always present; "no value" is an explicit null.
    static final Gson GSON =
            new GsonBuilder().disableHtmlEscaping().serializeNulls().create();

    public Response {
        headers = Map.copyOf(headers);
        cookies = List.copyOf(cookies);
    }

    public Response(int status, String contentType, byte[] body, Map<String, String> headers) {
        this(status, contentType, body, headers, List.of(), null);
    }

    /** A {@code text/event-stream} response; {@code stream} gets the open connection. */
    public static Response eventStream(Consumer<EventSink> stream) {
        return new Response(200, "text/event-stream", new byte[0], Map.of(), List.of(), stream);
    }

    public static Response json(int status, Object value) {
        return new Response(status, "application/json", GSON.toJson(value).getBytes(StandardCharsets.UTF_8), Map.of());
    }

    /** A response without a body, e.g. 204. */
    public static Response empty(int status) {
        return new Response(status, null, new byte[0], Map.of());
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
        return new Response(status, contentType, body, copy, cookies, stream);
    }

    public Response withCookies(List<String> more) {
        if (more.isEmpty()) {
            return this;
        }
        List<String> copy = new ArrayList<>(cookies);
        copy.addAll(more);
        return new Response(status, contentType, body, headers, copy, stream);
    }
}
