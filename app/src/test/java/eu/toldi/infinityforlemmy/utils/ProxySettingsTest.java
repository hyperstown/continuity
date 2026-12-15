package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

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
}
