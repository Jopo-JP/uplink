package io.github.jopojp.uplink.core.http;

import java.io.IOException;

/** The open response body of an event stream, provided by the transport. */
public interface EventSink {
    /** Writes and flushes; may block while the client is slow. */
    void write(byte[] bytes) throws IOException;

    /** Closes the connection; unblocks a pending {@link #write}. Safe to call more than once. */
    void close();
}
