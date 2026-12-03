package io.github.jopojp.uplink.core.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

/**
 * The web UI bundled into the mod jar under {@code uplink-web/} (see {@code webBundle} in the
 * build). Files are read once and kept in memory, compressible ones also gzipped.
 *
 * <ul>
 *   <li>Paths outside {@code /api/} serve the UI. Unknown page paths get {@code index.html} so the
 *       app can route on the client; unknown files (with an extension) get 404.
 *   <li>Hashed files under {@code assets/} are cached forever; {@code index.html} is revalidated.
 *   <li>HTML carries a strict, self-only Content Security Policy.
 * </ul>
 */
public final class WebUi {
    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self'; style-src 'self'; "
            + "img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; "
            + "base-uri 'none'; form-action 'self'; frame-ancestors 'none'";
    private static final String IMMUTABLE = "public, max-age=31536000, immutable";
    private static final Map<String, String> TYPES = Map.ofEntries(
            Map.entry("html", "text/html"),
            Map.entry("js", "text/javascript"),
            Map.entry("css", "text/css"),
            Map.entry("json", "application/json"),
            Map.entry("webmanifest", "application/manifest+json"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("png", "image/png"),
            Map.entry("ico", "image/x-icon"),
            Map.entry("woff2", "font/woff2"),
            Map.entry("woff", "font/woff"),
            Map.entry("txt", "text/plain"));
    private static final Set<String> COMPRESSIBLE = Set.of("html", "js", "css", "json", "webmanifest", "svg", "txt");

    private record Asset(byte[] body, byte[] gzip, String contentType) {}

    private static final WebUi NONE = new WebUi(Map.of());

    private final Map<String, Asset> assets;

    private WebUi(Map<String, Asset> assets) {
        this.assets = Map.copyOf(assets);
    }

    public static WebUi none() {
        return NONE;
    }

    /** The UI bundled into this jar, or {@link #none()} if the jar was built without it. */
    public static WebUi bundled() {
        return load(WebUi.class, "uplink-web");
    }

    /** Loads {@code <root>/files.txt} and the files it lists, next to {@code anchor}'s classes. */
    static WebUi load(Class<?> anchor, String root) {
        String index = read(anchor, "/" + root + "/files.txt")
                .map(bytes -> new String(bytes, StandardCharsets.UTF_8))
                .orElse("");
        Map<String, Asset> assets = new HashMap<>();
        for (String line : index.split("\n")) {
            String path = line.strip();
            if (path.isEmpty()) {
                continue;
            }
            byte[] body = read(anchor, "/" + root + "/" + path)
                    .orElseThrow(() -> new IllegalStateException("web UI file listed but missing: " + path));
            String extension = extension(path);
            byte[] gzip = COMPRESSIBLE.contains(extension) ? gzip(body) : null;
            assets.put(path, new Asset(body, gzip != null && gzip.length < body.length ? gzip : null, type(extension)));
        }
        return assets.containsKey("index.html") ? new WebUi(assets) : NONE;
    }

    public boolean isEmpty() {
        return assets.isEmpty();
    }

    /** The response for a request outside {@code /api/}, or empty if this is not a UI path. */
    Optional<Response> handle(Request request) {
        String path = request.path();
        if (assets.isEmpty() || path.equals("/api") || path.startsWith("/api/")) {
            return Optional.empty();
        }
        if (!request.method().equals("GET") && !request.method().equals("HEAD")) {
            return Optional.of(Response.problem(405, "Method Not Allowed").withHeader("Allow", "GET, HEAD"));
        }
        String file = path.startsWith("/") ? path.substring(1) : path;
        if (file.isEmpty()) {
            file = "index.html";
        }
        Asset asset = assets.get(file);
        if (asset == null) {
            String last = file.substring(file.lastIndexOf('/') + 1);
            if (file.startsWith("assets/") || last.contains(".")) {
                return Optional.of(Response.problem(404, "Not Found"));
            }
            file = "index.html";
            asset = assets.get(file);
        }
        boolean gzip = asset.gzip() != null && acceptsGzip(request.headers().get("accept-encoding"));
        Response response = new Response(200, asset.contentType(), gzip ? asset.gzip() : asset.body(), Map.of());
        if (asset.gzip() != null) {
            response = response.withHeader("Vary", "Accept-Encoding");
        }
        if (gzip) {
            response = response.withHeader("Content-Encoding", "gzip");
        }
        if (file.equals("index.html")) {
            return Optional.of(response.withHeader("Cache-Control", "no-cache")
                    .withHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY));
        }
        return Optional.of(response.withHeader("Cache-Control", file.startsWith("assets/") ? IMMUTABLE : "no-cache"));
    }

    private static boolean acceptsGzip(String header) {
        if (header == null) {
            return false;
        }
        for (String part : header.toLowerCase(Locale.ROOT).split(",")) {
            String[] coding = part.strip().split(";");
            if (coding[0].strip().equals("gzip")) {
                return coding.length < 2 || !coding[1].replace(" ", "").equals("q=0");
            }
        }
        return false;
    }

    private static String extension(String path) {
        int dot = path.lastIndexOf('.');
        return dot < 0 ? "" : path.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String type(String extension) {
        return TYPES.getOrDefault(extension, "application/octet-stream");
    }

    private static Optional<byte[]> read(Class<?> anchor, String resource) {
        try (InputStream in = anchor.getResourceAsStream(resource)) {
            return in == null ? Optional.empty() : Optional.of(in.readAllBytes());
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + resource, e);
        }
    }

    private static byte[] gzip(byte[] body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(body.length / 3);
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(body);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
