package io.github.jopojp.uplink.core.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Transport based on the JDK's {@code com.sun.net.httpserver}. Only loaded via {@link WebServers}. */
final class JdkWebServer implements WebServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(JdkWebServer.class);

    private final HttpServer server;
    private final ThreadPoolExecutor executor;
    private final int maxRequestBytes;
    private volatile boolean stopped;

    private JdkWebServer(HttpServer server, ThreadPoolExecutor executor, int maxRequestBytes) {
        this.server = server;
        this.executor = executor;
        this.maxRequestBytes = maxRequestBytes;
    }

    static JdkWebServer start(WebServerConfig config, Router router) throws IOException {
        AtomicInteger counter = new AtomicInteger();
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                config.threads(),
                config.threads(),
                30,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(Math.max(1, config.queueSize())),
                runnable -> {
                    Thread thread = new Thread(runnable, "Uplink HTTP " + counter.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
        executor.allowCoreThreadTimeOut(true);

        HttpServer server = HttpServer.create(new InetSocketAddress(config.bind(), config.port()), 0);
        JdkWebServer webServer = new JdkWebServer(server, executor, config.maxRequestBytes());
        server.createContext("/", exchange -> webServer.handle(exchange, router));
        // When all workers are busy and the queue is full, the JDK server closes the connection.
        server.setExecutor(executor);
        server.start();
        return webServer;
    }

    private void handle(HttpExchange exchange, Router router) throws IOException {
        Response response;
        try {
            response = readRequest(exchange)
                    .map(router::dispatch)
                    .orElseGet(() -> Response.problem(413, "Content Too Large"));
        } catch (IOException e) {
            LOGGER.debug("HTTP connection error", e);
            exchange.close();
            return;
        }
        if (response.stream() != null && !exchange.getRequestMethod().equalsIgnoreCase("HEAD")) {
            openStream(exchange, response);
            return;
        }
        try (exchange) {
            write(exchange, response);
        } catch (IOException e) {
            LOGGER.debug("HTTP connection error", e);
        }
    }

    /** Sends the headers and hands the open exchange to the stream; it closes the exchange. */
    private static void openStream(HttpExchange exchange, Response response) {
        try {
            setHeaders(exchange, response);
            exchange.getResponseHeaders().set("X-Accel-Buffering", "no");
            exchange.sendResponseHeaders(response.status(), 0);
        } catch (IOException e) {
            LOGGER.debug("HTTP connection error", e);
            exchange.close();
            return;
        }
        OutputStream out = exchange.getResponseBody();
        response.stream().accept(new EventSink() {
            @Override
            public void write(byte[] bytes) throws IOException {
                out.write(bytes);
                out.flush();
            }

            @Override
            public void close() {
                exchange.close();
            }
        });
    }

    private java.util.Optional<Request> readRequest(HttpExchange exchange) throws IOException {
        Map<String, String> headers = new HashMap<>();
        for (Map.Entry<String, List<String>> entry :
                exchange.getRequestHeaders().entrySet()) {
            if (!entry.getValue().isEmpty()) {
                headers.put(entry.getKey().toLowerCase(Locale.ROOT), String.join(", ", entry.getValue()));
            }
        }
        String declared = headers.get("content-length");
        if (declared != null) {
            try {
                if (Long.parseLong(declared.trim()) > maxRequestBytes) {
                    return java.util.Optional.empty();
                }
            } catch (NumberFormatException e) {
                return java.util.Optional.empty();
            }
        }
        byte[] body;
        try (InputStream in = exchange.getRequestBody()) {
            body = in.readNBytes(maxRequestBytes + 1);
        }
        if (body.length > maxRequestBytes) {
            return java.util.Optional.empty();
        }
        String remote = exchange.getRemoteAddress().getAddress().getHostAddress();
        return java.util.Optional.of(new Request(
                        exchange.getRequestMethod().toUpperCase(Locale.ROOT),
                        exchange.getRequestURI().getRawPath(),
                        headers,
                        body,
                        remote)
                .withRawQuery(exchange.getRequestURI().getRawQuery()));
    }

    private static void setHeaders(HttpExchange exchange, Response response) {
        var responseHeaders = exchange.getResponseHeaders();
        if (response.contentType() != null) {
            String type = response.contentType();
            responseHeaders.set("Content-Type", isText(type) ? type + "; charset=utf-8" : type);
        }
        responseHeaders.set("X-Content-Type-Options", "nosniff");
        responseHeaders.set("X-Frame-Options", "DENY");
        responseHeaders.set("Referrer-Policy", "no-referrer");
        // Responses override this where caching is safe (hashed UI assets).
        responseHeaders.set("Cache-Control", "no-store");
        response.headers().forEach(responseHeaders::set);
        response.cookies().forEach(cookie -> responseHeaders.add("Set-Cookie", cookie));
    }

    private static boolean isText(String type) {
        return type.startsWith("text/") || type.endsWith("json") || type.equals("image/svg+xml");
    }

    private static void write(HttpExchange exchange, Response response) throws IOException {
        setHeaders(exchange, response);
        byte[] body = response.body();
        boolean head = exchange.getRequestMethod().equalsIgnoreCase("HEAD");
        exchange.sendResponseHeaders(response.status(), head || body.length == 0 ? -1 : body.length);
        if (!head && body.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
    }

    @Override
    public int port() {
        return server.getAddress().getPort();
    }

    @Override
    public synchronized void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        server.stop(0);
        executor.shutdownNow();
    }
}
