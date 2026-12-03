package io.github.jopojp.uplink.core.metrics;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JvmStatsTest {
    @Test
    void reportsPlausibleValues() {
        JvmStats.Snapshot snapshot = JvmStats.snapshot();

        assertFalse(snapshot.javaVersion().isBlank());
        assertTrue(snapshot.availableProcessors() >= 1);
        assertTrue(snapshot.usedBytes() > 0);
        assertTrue(snapshot.usedBytes() <= snapshot.committedBytes());
        assertTrue(snapshot.committedBytes() <= snapshot.maxBytes());
        for (Double load : new Double[] {snapshot.processCpuLoad(), snapshot.systemCpuLoad()}) {
            assertTrue(load == null || (load >= 0 && load <= 1), "load " + load);
        }
    }
}
