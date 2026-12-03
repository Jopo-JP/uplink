package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WebServerConfigTest {
    @Test
    void defaultsBindLoopbackOnPort25580() {
        WebServerConfig config = WebServerConfig.defaults();

        assertTrue(config.enabled());
        assertEquals("127.0.0.1", config.bind());
        assertEquals(25580, config.port());
        assertFalse(config.bindsAllInterfaces());
    }

    @Test
    void wildcardBindIsFlagged() {
        assertTrue(WebServerConfig.defaults().withBind("0.0.0.0").bindsAllInterfaces());
        assertTrue(WebServerConfig.defaults().withBind("::").bindsAllInterfaces());
    }

    @Test
    void rejectsInvalidPort() {
        assertThrows(
                IllegalArgumentException.class, () -> WebServerConfig.defaults().withPort(70000));
        assertThrows(
                IllegalArgumentException.class, () -> WebServerConfig.defaults().withPort(-1));
    }

    @Test
    void portZeroMeansEphemeralForTests() {
        assertEquals(0, WebServerConfig.defaults().withPort(0).port());
    }
}
