package io.github.jopojp.uplink.core.http;

/** The web server could not be started (missing JDK module, port in use, ...). */
public final class WebServerUnavailableException extends Exception {
    public WebServerUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
