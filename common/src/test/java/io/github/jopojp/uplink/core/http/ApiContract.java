package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.dialect.Dialects;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Checks real HTTP responses against {@code api/openapi.yaml}, which Gradle puts on the test
 * classpath.
 */
final class ApiContract {
    private static final String SPEC = "openapi.yaml";
    private static final Set<String> METHODS = Set.of("get", "put", "post", "delete", "patch", "head", "options");
    private static final JsonNode DOCUMENT = read();
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDialect(Dialects.getOpenApi31());

    /**
     * An operation in the spec, with its {@code x-uplink-access} value (null if missing) and the
     * single scope in {@code x-uplink-scopes} (null if none).
     */
    record Operation(String method, String path, String access, String scope) {}

    /** Whether the operation accepts API tokens ({@code apiToken} in its security). */
    static boolean acceptsTokens(Operation operation) {
        JsonNode security = DOCUMENT.at(
                "/paths/" + escape(operation.path()) + "/" + operation.method().toLowerCase(Locale.ROOT) + "/security");
        for (JsonNode requirement : security) {
            if (requirement.has("apiToken")) {
                return true;
            }
        }
        return false;
    }

    /** Whether the operation is documented without authentication ({@code security: []}). */
    static boolean documentedAsAnonymous(Operation operation) {
        JsonNode security = DOCUMENT.at(
                "/paths/" + escape(operation.path()) + "/" + operation.method().toLowerCase(Locale.ROOT) + "/security");
        JsonNode effective = security.isMissingNode() ? DOCUMENT.path("security") : security;
        return effective.isMissingNode() || effective.isEmpty();
    }

    private ApiContract() {}

    private static JsonNode read() {
        try (InputStream in = ApiContract.class.getClassLoader().getResourceAsStream(SPEC)) {
            if (in == null) {
                throw new IllegalStateException(SPEC + " is not on the test classpath");
            }
            return new YAMLMapper().readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Operation> operations() {
        List<Operation> result = new ArrayList<>();
        for (Map.Entry<String, JsonNode> path : DOCUMENT.path("paths").properties()) {
            for (Map.Entry<String, JsonNode> operation : path.getValue().properties()) {
                if (METHODS.contains(operation.getKey())) {
                    JsonNode access = operation.getValue().get("x-uplink-access");
                    JsonNode scopes = operation.getValue().get("x-uplink-scopes");
                    result.add(new Operation(
                            operation.getKey().toUpperCase(Locale.ROOT),
                            path.getKey(),
                            access == null ? null : access.asString(),
                            scopes == null || scopes.isEmpty()
                                    ? null
                                    : scopes.get(0).asString()));
                }
            }
        }
        return result;
    }

    /** Whether the operation answers with a {@code text/event-stream} (checked separately). */
    static boolean isEventStream(String method, String path) {
        return DOCUMENT.at("/paths/" + escape(path) + "/" + method.toLowerCase(Locale.ROOT) + "/responses/200/content")
                .has("text/event-stream");
    }

    /** Asserts that {@code response} to {@code method path} is documented and matches its schema. */
    static void assertMatches(String method, String path, HttpResponse<String> response) {
        String operationPointer = "/paths/" + escape(path) + "/" + method.toLowerCase(Locale.ROOT);
        JsonNode operation = DOCUMENT.at(operationPointer);
        assertFalse(operation.isMissingNode(), method + " " + path + " is not in the spec");

        String status = String.valueOf(response.statusCode());
        JsonNode responses = operation.path("responses");
        String key = responses.has(status) ? status : "default";
        assertTrue(responses.has(key), method + " " + path + ": status " + status + " is not documented");
        String responsePointer = operationPointer + "/responses/" + key;
        JsonNode ref = responses.path(key).get("$ref");
        if (ref != null) {
            responsePointer = ref.asString().substring(1);
        }

        JsonNode documented = DOCUMENT.at(responsePointer + "/content");
        if (documented.isMissingNode()) {
            assertTrue(response.body().isEmpty(), method + " " + path + " " + status + ": expected no body");
            return;
        }
        String contentType = response.headers()
                .firstValue("Content-Type")
                .map(value -> value.split(";", 2)[0].strip())
                .orElse("");
        JsonNode content = DOCUMENT.at(responsePointer + "/content");
        assertTrue(
                content.has(contentType),
                method + " " + path + " " + status + ": content type '" + contentType + "' is not documented");
        assertValid(responsePointer + "/content/" + escape(contentType) + "/schema", response.body());
    }

    /** Asserts that {@code json} matches the schema at JSON pointer {@code pointer} in the spec. */
    static void assertValid(String pointer, String json) {
        List<String> errors = errors(pointer, json);
        if (!errors.isEmpty()) {
            fail("Body does not match " + pointer + ": " + errors + "\nBody: " + json);
        }
    }

    static List<String> errors(String pointer, String json) {
        Schema schema = REGISTRY.getSchema(SchemaLocation.of("classpath:" + SPEC + "#" + pointer));
        return schema.validate(json, InputFormat.JSON).stream()
                .map(Object::toString)
                .toList();
    }

    private static String escape(String token) {
        return token.replace("~", "~0").replace("/", "~1");
    }
}
