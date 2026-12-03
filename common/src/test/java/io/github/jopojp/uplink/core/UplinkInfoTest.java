package io.github.jopojp.uplink.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class UplinkInfoTest {
    @Test
    void modIdMatchesMetadata() {
        assertEquals("uplink", UplinkInfo.MOD_ID);
    }

    @Test
    void versionComesFromTheBuildResource() {
        assertEquals("1.2.3-test", UplinkInfo.version());
    }
}
