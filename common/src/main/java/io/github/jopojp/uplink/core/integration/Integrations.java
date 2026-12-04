package io.github.jopojp.uplink.core.integration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Detects and starts the integrations of one server run (ADR 0010). */
public final class Integrations {
    private static final Logger LOGGER = LoggerFactory.getLogger(Integrations.class);

    /** Finds the installed version of a mod by id. */
    @FunctionalInterface
    public interface ModLookup {
        Optional<String> version(String modId);
    }

    private final List<IntegrationStatus> inactive = new ArrayList<>();
    private final Map<String, IntegrationHandle> handles = new LinkedHashMap<>();
    private final List<String> order = new ArrayList<>();

    private Integrations() {}

    public static Integrations none() {
        return new Integrations();
    }

    /** Starts every spec whose mod is installed in a tested version. Never throws. */
    public static Integrations start(List<IntegrationSpec> specs, ModLookup mods) {
        Integrations integrations = new Integrations();
        for (IntegrationSpec spec : specs) {
            integrations.order.add(spec.modId());
            Optional<String> installed;
            try {
                installed = mods.version(spec.modId());
            } catch (RuntimeException e) {
                installed = Optional.empty();
            }
            if (installed.isEmpty()) {
                integrations.inactive.add(new IntegrationStatus(
                        spec.modId(), spec.name(), null, IntegrationStatus.State.NOT_INSTALLED, "not installed"));
                continue;
            }
            String version = installed.get();
            if (!spec.testedVersions().contains(version)) {
                String detail =
                        "version " + version + " is not supported; tested: " + String.join(", ", spec.testedVersions());
                LOGGER.warn("{} integration off: {}", spec.name(), detail);
                integrations.inactive.add(new IntegrationStatus(
                        spec.modId(), spec.name(), version, IntegrationStatus.State.UNSUPPORTED_VERSION, detail));
                continue;
            }
            try {
                Integration integration = spec.factory().apply(version);
                integration.start();
                integrations.handles.put(spec.modId(), new IntegrationHandle(spec, version, integration));
                LOGGER.info("{} {} integration active", spec.name(), version);
            } catch (Exception | LinkageError e) {
                LOGGER.error("{} integration failed to start: {}", spec.name(), e.toString(), e);
                integrations.inactive.add(new IntegrationStatus(
                        spec.modId(), spec.name(), version, IntegrationStatus.State.FAILED, e.toString()));
            }
        }
        return integrations;
    }

    /** The integration for a mod id, if it started and has not failed since. */
    public Optional<IntegrationHandle> active(String modId) {
        return Optional.ofNullable(handles.get(modId)).filter(IntegrationHandle::isActive);
    }

    /** One status per spec, in spec order. */
    public List<IntegrationStatus> statuses() {
        List<IntegrationStatus> result = new ArrayList<>();
        for (String id : order) {
            IntegrationHandle handle = handles.get(id);
            if (handle != null) {
                result.add(handle.status());
            } else {
                inactive.stream()
                        .filter(status -> status.modId().equals(id))
                        .findFirst()
                        .ifPresent(result::add);
            }
        }
        return result;
    }

    public void stop() {
        handles.values().forEach(IntegrationHandle::stop);
    }
}
