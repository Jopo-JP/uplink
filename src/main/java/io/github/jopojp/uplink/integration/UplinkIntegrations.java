package io.github.jopojp.uplink.integration;

import io.github.jopojp.uplink.core.integration.IntegrationSpec;
import io.github.jopojp.uplink.core.integration.flux.FluxSource;
import java.util.ArrayList;
import java.util.List;

/**
 * The integrations of this target (ADR 0010). Adapters are named by class, so their classes and
 * the other mod's classes load only when the mod is installed in a tested version.
 */
public final class UplinkIntegrations {
    private UplinkIntegrations() {}

    public static List<IntegrationSpec> specs() {
        List<IntegrationSpec> specs = new ArrayList<>();
        //? if forge {
        specs.add(IntegrationSpec.reflective(
                FluxSource.MOD_ID,
                "Flux Networks",
                List.of("7.2.1.15"),
                "io.github.jopojp.uplink.integration.flux.FluxNetworksAdapter"));
        //?}
        return specs;
    }
}
