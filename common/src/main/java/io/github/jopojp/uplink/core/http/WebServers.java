package io.github.jopojp.uplink.core.http;

import java.io.IOException;

/** Creates the web server using the best available transport. */
public final class WebServers {
    private static final String JDK_SERVER_CLASS = "com.sun.net.httpserver.HttpServer";

    private WebServers() {}

    /** Whether the JDK module {@code jdk.httpserver} is present in this Java runtime. */
    public static boolean jdkHttpServerAvailable() {
        try {
            Class.forName(JDK_SERVER_CLASS, false, WebServers.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    public static WebServer start(WebServerConfig config, Router router) throws WebServerUnavailableException {
        if (!jdkHttpServerAvailable()) {
            throw new WebServerUnavailableException(
                    "The Java runtime has no 'jdk.httpserver' module; Uplink's web server is disabled.", null);
        }
        try {
            // Loaded only after the availability check, so a missing module cannot break class loading.
            return JdkWebServer.start(config, router);
        } catch (IOException e) {
            throw new WebServerUnavailableException(
                    "Could not bind " + config.bind() + ":" + config.port() + " (" + e.getMessage() + ")", e);
        }
    }
}
