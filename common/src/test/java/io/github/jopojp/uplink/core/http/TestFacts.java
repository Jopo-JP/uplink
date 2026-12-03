package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.server.ServerFacts;
import java.time.Instant;
import java.util.List;

final class TestFacts {
    static final ServerFacts FACTS = new ServerFacts(
            "1.20.1",
            "forge",
            "47.4.29",
            "0.2.0",
            false,
            Instant.parse("2026-12-03T18:00:00Z"),
            List.of(
                    new ServerFacts.Mod("uplink", "Uplink", "0.2.0"),
                    new ServerFacts.Mod("forge", "Forge", "47.4.29")));

    private TestFacts() {}
}
