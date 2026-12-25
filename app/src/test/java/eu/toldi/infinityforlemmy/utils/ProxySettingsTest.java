package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.net.InetSocketAddress;
import java.net.Proxy;

public class ProxySettingsTest {
    @Test
    public void acceptsOnlyPortsInRange() {
        assertEquals(1080, ProxySettings.parsePort(" 1080 "));
        assertEquals(0, ProxySettings.parsePort("0"));
        assertEquals(65535, ProxySettings.parsePort("65535"));
        assertEquals(-1, ProxySettings.parsePort("65536"));
        assertEquals(-1, ProxySettings.parsePort("-1"));
        assertEquals(-1, ProxySettings.parsePort("socks"));
        assertEquals(-1, ProxySettings.parsePort(null));
    }

    @Test
    public void namesProxiesForWebPages() {
        assertEquals("http://proxy.test:8080", address(Proxy.Type.HTTP, "proxy.test", 8080));
        assertEquals("socks://127.0.0.1:1080", address(Proxy.Type.SOCKS, "127.0.0.1", 1080));
        assertEquals("socks://[::1]:1080", address(Proxy.Type.SOCKS, "::1", 1080));
        assertEquals("http://[::1]:80", address(Proxy.Type.HTTP, "[::1]", 80));
    }

    private static String address(Proxy.Type type, String host, int port) {
        return ProxySettings.address(new Proxy(type, InetSocketAddress.createUnresolved(host, port)));
    }
}
