package io.github.jopojp.uplink.core.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IntegrationsTest {
    /** Installed mods: id -> version. */
    private static Integrations.ModLookup mods(Map<String, String> installed) {
        return id -> Optional.ofNullable(installed.get(id));
    }

    private static final class Probe implements Integration {
        final AtomicInteger started = new AtomicInteger();
        RuntimeException startFailure;

        @Override
        public void start() {
            started.incrementAndGet();
            if (startFailure != null) {
                throw startFailure;
            }
        }

        @Override
        public void stop() {}
    }

    private static IntegrationSpec spec(Probe probe) {
        return new IntegrationSpec("fluxnetworks", "Flux Networks", List.of("7.2.1.15"), version -> probe);
    }

    @Test
    void aMissingModIsNotLoaded() {
        Probe probe = new Probe();
        Integrations integrations = Integrations.start(List.of(spec(probe)), mods(Map.of()));

        assertEquals(0, probe.started.get(), "the adapter class is never touched");
        IntegrationStatus status = integrations.statuses().get(0);
        assertEquals(IntegrationStatus.State.NOT_INSTALLED, status.state());
        assertTrue(integrations.active("fluxnetworks").isEmpty());
    }

    @Test
    void aTestedVersionStarts() {
        Probe probe = new Probe();
        Integrations integrations = Integrations.start(List.of(spec(probe)), mods(Map.of("fluxnetworks", "7.2.1.15")));

        assertEquals(1, probe.started.get());
        assertEquals(
                IntegrationStatus.State.ACTIVE, integrations.statuses().get(0).state());
        assertEquals("7.2.1.15", integrations.statuses().get(0).version());
        assertTrue(integrations.active("fluxnetworks").isPresent());
    }

    @Test
    void anUntestedVersionIsSkipped() {
        Probe probe = new Probe();
        Integrations integrations = Integrations.start(List.of(spec(probe)), mods(Map.of("fluxnetworks", "7.3.0")));

        assertEquals(0, probe.started.get());
        IntegrationStatus status = integrations.statuses().get(0);
        assertEquals(IntegrationStatus.State.UNSUPPORTED_VERSION, status.state());
        assertTrue(status.detail().contains("7.2.1.15"), status.detail());
    }

    @Test
    void aFailingStartDisablesOnlyThatIntegration() {
        Probe broken = new Probe();
        broken.startFailure = new IllegalStateException("boom");
        Probe healthy = new Probe();
        Integrations integrations = Integrations.start(
                List.of(spec(broken), new IntegrationSpec("other", "Other", List.of("1.0"), version -> healthy)),
                mods(Map.of("fluxnetworks", "7.2.1.15", "other", "1.0")));

        assertEquals(
                IntegrationStatus.State.FAILED, integrations.statuses().get(0).state());
        assertTrue(integrations.statuses().get(0).detail().contains("boom"));
        assertEquals(
                IntegrationStatus.State.ACTIVE, integrations.statuses().get(1).state());
    }

    @Test
    void linkageErrorsFromTheAdapterAreContained() {
        IntegrationSpec spec = new IntegrationSpec("fluxnetworks", "Flux Networks", List.of("7.2.1.15"), version -> {
            throw new NoClassDefFoundError("sonar/fluxnetworks/api/network/IFluxNetwork");
        });
        Integrations integrations = Integrations.start(List.of(spec), mods(Map.of("fluxnetworks", "7.2.1.15")));

        assertEquals(
                IntegrationStatus.State.FAILED, integrations.statuses().get(0).state());
    }

    @Test
    void callsIntoAnIntegrationDisableItOnFailureButNeverSwallowVmErrors() {
        Probe probe = new Probe();
        Integrations integrations = Integrations.start(List.of(spec(probe)), mods(Map.of("fluxnetworks", "7.2.1.15")));
        IntegrationHandle handle = integrations.active("fluxnetworks").orElseThrow();

        assertEquals(Optional.of(3), handle.call(integration -> 3));
        assertThrows(
                OutOfMemoryError.class,
                () -> handle.call(integration -> {
                    throw new OutOfMemoryError("test");
                }));
        assertEquals(
                IntegrationStatus.State.ACTIVE, integrations.statuses().get(0).state());

        assertEquals(Optional.empty(), handle.call(integration -> {
            throw new AbstractMethodError("changed API");
        }));
        assertEquals(
                IntegrationStatus.State.FAILED, integrations.statuses().get(0).state());
        assertFalse(handle.isActive());
        assertEquals(Optional.empty(), handle.call(integration -> 4), "no further calls after a failure");
    }
}
