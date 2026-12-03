package io.github.jopojp.uplink.core.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class LevelTicksTest {
    private long now;
    private final LevelTicks ticks = new LevelTicks(() -> now);

    @Test
    void measuresEachDimensionSeparately() {
        for (int i = 0; i < 100; i++) {
            ticks.started("minecraft:overworld");
            now += TimeUnit.MILLISECONDS.toNanos(8);
            ticks.ended("minecraft:overworld");
            ticks.started("minecraft:the_nether");
            now += TimeUnit.MILLISECONDS.toNanos(2);
            ticks.ended("minecraft:the_nether");
            now += TimeUnit.MILLISECONDS.toNanos(40);
        }

        assertEquals(8.0, ticks.snapshot("minecraft:overworld").orElseThrow().msptMean10s(), 0.001);
        assertEquals(2.0, ticks.snapshot("minecraft:the_nether").orElseThrow().msptMean10s(), 0.001);
        assertTrue(ticks.snapshot("minecraft:the_end").isEmpty());
    }

    @Test
    void endWithoutStartIsIgnored() {
        ticks.ended("minecraft:overworld");

        assertTrue(ticks.snapshot("minecraft:overworld").isEmpty());
    }

    @Test
    void snapshotsSortPlayersByName() {
        WorldSnapshot snapshot = new WorldSnapshot(
                List.of(
                        new WorldSnapshot.Player(UUID.randomUUID(), "steve", 30),
                        new WorldSnapshot.Player(UUID.randomUUID(), "Alex", 12)),
                20,
                List.of());

        assertEquals("Alex", snapshot.players().get(0).name());
    }
}
