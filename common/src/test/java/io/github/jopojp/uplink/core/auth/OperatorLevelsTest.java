package io.github.jopojp.uplink.core.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OperatorLevelsTest {
    private static final UUID ALEX = UUID.randomUUID();

    @Test
    void unknownPlayersHaveLevelZero() {
        assertEquals(0, new OperatorLevels().level(ALEX));
    }

    @Test
    void updateReplacesTheSnapshot() {
        OperatorLevels levels = new OperatorLevels();
        Map<UUID, Integer> source = new HashMap<>(Map.of(ALEX, 4));

        levels.update(source);
        source.put(ALEX, 0); // later changes to the source map do not leak in

        assertEquals(4, levels.level(ALEX));
        levels.update(Map.of());
        assertEquals(0, levels.level(ALEX));
    }

    @Test
    void rejectsInvalidLevels() {
        assertThrows(IllegalArgumentException.class, () -> new OperatorLevels().update(Map.of(ALEX, 5)));
    }
}
