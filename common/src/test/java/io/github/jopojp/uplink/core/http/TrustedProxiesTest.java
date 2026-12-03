package io.github.jopojp.uplink.core.http;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TrustedProxiesTest {
    @Test
    void noneTrustsNothing() {
        assertFalse(TrustedProxies.none().contains("127.0.0.1"));
    }

    @Test
    void matchesSingleAddressesAndRanges() {
        TrustedProxies proxies = TrustedProxies.parse(List.of("127.0.0.1", "172.18.0.0/16", "fd00::/8", "::1"));

        assertTrue(proxies.contains("127.0.0.1"));
        assertFalse(proxies.contains("127.0.0.2"));
        assertTrue(proxies.contains("172.18.4.2"));
        assertFalse(proxies.contains("172.19.0.1"));
        assertTrue(proxies.contains("fd12:3456::1"));
        assertTrue(proxies.contains("0:0:0:0:0:0:0:1"));
        assertFalse(proxies.contains("2001:db8::1"));
    }

    @Test
    void ignoresInvalidAddressesToCheck() {
        TrustedProxies proxies = TrustedProxies.parse(List.of("0.0.0.0/0"));

        assertFalse(proxies.contains("not-an-ip"));
        assertFalse(proxies.contains(""));
    }

    @Test
    void rejectsHostNamesAndBadRanges() {
        assertThrows(IllegalArgumentException.class, () -> TrustedProxies.parse(List.of("proxy.local")));
        assertThrows(IllegalArgumentException.class, () -> TrustedProxies.parse(List.of("10.0.0.0/33")));
        assertThrows(IllegalArgumentException.class, () -> TrustedProxies.parse(List.of("10.0.0/8")));
    }
}
