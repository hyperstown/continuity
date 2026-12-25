package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class MagnetLinkTest {
    private static final String HASH = "magnet:?xt=urn:btih:c9e15763f722f23e98a29decdfae341b98d53056";

    @Test
    public void namesWhatIsDownloaded() {
        assertEquals("Tea & more.mp4", MagnetLink.nameOf(HASH + "&dn=Tea+%26%20more.mp4&tr=udp%3A%2F%2Fexample.org"));
        assertEquals("Zażółć", MagnetLink.nameOf("magnet:?dn=Za%C5%BC%C3%B3%C5%82%C4%87&xt=urn:btih:5"));
    }

    @Test
    public void hasNoNameWithoutOne() {
        assertNull(MagnetLink.nameOf(HASH));
        assertNull(MagnetLink.nameOf(HASH + "&dn=&tr=x"));
        assertNull(MagnetLink.nameOf(HASH + "&dn=100%"));
        assertNull(MagnetLink.nameOf("https://example.org/?a=1&dn=Tea"));
    }

    @Test
    public void isNoVideoItself() {
        assertEquals(MediaKind.NONE, MediaKind.of(null, HASH + "&dn=Tea.mp4"));
    }
}
