package io.github.jopojp.uplink.core.http;

import io.github.jopojp.uplink.core.auth.ApiTokens;
import io.github.jopojp.uplink.core.auth.CredentialStore;
import io.github.jopojp.uplink.core.auth.Scopes;
import io.github.jopojp.uplink.core.security.InstanceKey;
import io.github.jopojp.uplink.core.security.KeyPurpose;
import io.github.jopojp.uplink.core.security.SecretHasher;
import io.github.jopojp.uplink.core.server.ServerFacts;
import io.github.jopojp.uplink.core.server.WorldSnapshot;
import io.github.jopojp.uplink.core.server.WorldState;
import io.github.jopojp.uplink.core.settings.PlayerSettings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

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

    /** Two players and one dimension, as the server thread would sample them. */
    static WorldState world() {
        WorldState world = new WorldState();
        world.set(new WorldSnapshot(
                List.of(
                        new WorldSnapshot.Player(UUID.fromString("00000000-0000-0000-0000-00000000a1e4"), "Alex", 12),
                        new WorldSnapshot.Player(UUID.fromString("00000000-0000-0000-0000-0000000057e7"), "Steve", 48)),
                20,
                List.of(
                        new WorldSnapshot.Dimension("minecraft:overworld", 441, 312, 6.2, 14.8),
                        new WorldSnapshot.Dimension("minecraft:the_end", 0, 0, null, null))));
        return world;
    }

    /** API tokens in a temporary credential store, with one token. */
    static ApiTokens tokens() {
        try {
            CredentialStore store = CredentialStore.load(
                    Files.createTempDirectory("uplink-tokens").resolve("credentials.json"), Runnable::run);
            ApiTokens tokens = new ApiTokens(
                    store, new SecretHasher(InstanceKey.generate(), KeyPurpose.API_TOKEN), Clock.systemUTC());
            tokens.create("grafana", Set.of(Scopes.SERVER_READ), "Alex", Optional.empty());
            return tokens;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Personal settings in a temporary file. */
    static PlayerSettings settings() {
        try {
            return PlayerSettings.load(
                    Files.createTempDirectory("uplink-settings").resolve("settings.json"), Runnable::run);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private TestFacts() {}
}
