package io.github.jopojp.uplink.core.integration;

/**
 * @param version the installed version, null if the mod is not installed
 * @param detail why the integration is not active; empty when active
 */
public record IntegrationStatus(String modId, String name, String version, State state, String detail) {
    public enum State {
        NOT_INSTALLED,
        UNSUPPORTED_VERSION,
        ACTIVE,
        FAILED
    }
}
