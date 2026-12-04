package io.github.jopojp.uplink.core.integration;

import java.util.Optional;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Calls into one active integration; the first failure disables it for the rest of the run. */
public final class IntegrationHandle {
    private static final Logger LOGGER = LoggerFactory.getLogger(IntegrationHandle.class);

    private final IntegrationSpec spec;
    private final String version;
    private final Integration integration;
    private volatile String failure;

    IntegrationHandle(IntegrationSpec spec, String version, Integration integration) {
        this.spec = spec;
        this.version = version;
        this.integration = integration;
    }

    public Integration integration() {
        return integration;
    }

    public boolean isActive() {
        return failure == null;
    }

    /**
     * Runs {@code call} against the integration. Exceptions and linkage errors disable the
     * integration and return empty; {@link VirtualMachineError}s (out of memory, ...) propagate.
     */
    public <T> Optional<T> call(Function<Integration, T> call) {
        if (failure != null) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(call.apply(integration));
        } catch (RuntimeException | LinkageError e) {
            disable(e);
            return Optional.empty();
        }
    }

    void disable(Throwable cause) {
        synchronized (this) {
            if (failure != null) {
                return;
            }
            failure = cause.toString();
        }
        LOGGER.error("{} integration disabled after an error: {}", spec.name(), cause.toString(), cause);
        try {
            integration.stop();
        } catch (Exception | LinkageError e) {
            LOGGER.debug("Stopping the failed {} integration failed too", spec.name(), e);
        }
    }

    void stop() {
        if (failure != null) {
            return;
        }
        try {
            integration.stop();
        } catch (Exception | LinkageError e) {
            LOGGER.warn("Stopping the {} integration failed: {}", spec.name(), e.toString());
        }
    }

    IntegrationStatus status() {
        String reason = failure;
        return reason == null
                ? new IntegrationStatus(spec.modId(), spec.name(), version, IntegrationStatus.State.ACTIVE, "")
                : new IntegrationStatus(spec.modId(), spec.name(), version, IntegrationStatus.State.FAILED, reason);
    }
}
