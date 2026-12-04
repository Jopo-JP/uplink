package io.github.jopojp.uplink.core.integration;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * How to detect and load one integration.
 *
 * @param modId the other mod's id
 * @param testedVersions installed versions the adapter is known to work with; others are skipped
 * @param factory creates the adapter for the installed version; must not touch the adapter class
 *     before it runs (use {@link #reflective})
 */
public record IntegrationSpec(
        String modId, String name, List<String> testedVersions, Function<String, Integration> factory) {
    public IntegrationSpec {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(name, "name");
        testedVersions = List.copyOf(testedVersions);
        Objects.requireNonNull(factory, "factory");
    }

    /**
     * A spec whose adapter is created by class name, so that neither the adapter nor the other
     * mod's classes are loaded or verified unless the mod is installed.
     */
    public static IntegrationSpec reflective(String modId, String name, List<String> testedVersions, String adapter) {
        return new IntegrationSpec(modId, name, testedVersions, version -> {
            try {
                return (Integration) Class.forName(adapter, true, IntegrationSpec.class.getClassLoader())
                        .getDeclaredConstructor()
                        .newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot create " + adapter + ": " + e, e);
            }
        });
    }
}
