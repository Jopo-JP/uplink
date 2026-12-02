package io.github.jopojp.uplink.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class UplinkLifecycleTest {
    private final List<String> events = new ArrayList<>();

    private final UplinkLifecycle lifecycle = new UplinkLifecycle(new UplinkLifecycle.Listener() {
        @Override
        public void onStart(ServerKind kind) {
            events.add("start:" + kind);
        }

        @Override
        public void onStop() {
            events.add("stop");
        }
    });

    @Test
    void startsOnceForALogicalServer() {
        lifecycle.serverStarting(ServerKind.DEDICATED);
        lifecycle.serverStarting(ServerKind.DEDICATED);

        assertTrue(lifecycle.isRunning());
        assertEquals(List.of("start:DEDICATED"), events);
    }

    @Test
    void stopWithoutStartIsIgnored() {
        lifecycle.serverStopped();

        assertFalse(lifecycle.isRunning());
        assertEquals(List.of(), events);
    }

    @Test
    void canRestartForTheNextIntegratedWorld() {
        lifecycle.serverStarting(ServerKind.INTEGRATED);
        lifecycle.serverStopped();
        lifecycle.serverStarting(ServerKind.INTEGRATED);

        assertEquals(List.of("start:INTEGRATED", "stop", "start:INTEGRATED"), events);
        assertTrue(lifecycle.isRunning());
    }

    @Test
    void stopsOnlyOnce() {
        lifecycle.serverStarting(ServerKind.DEDICATED);
        lifecycle.serverStopped();
        lifecycle.serverStopped();

        assertEquals(List.of("start:DEDICATED", "stop"), events);
    }
}
