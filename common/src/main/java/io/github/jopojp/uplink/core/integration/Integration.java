package io.github.jopojp.uplink.core.integration;

/**
 * An adapter to another mod (ADR 0010). Its class is loaded only after the mod was detected in a
 * tested version, and every call into it goes through an {@link IntegrationHandle}, so a failure
 * (including a {@link LinkageError} from a changed mod API) disables only this integration.
 */
public interface Integration {
    /** Called once on server start, on the server thread. */
    void start() throws Exception;

    /** Called once on server stop. */
    default void stop() throws Exception {}
}
