package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MediaKindTest {
    private static void assertKind(MediaKind kind, String contentType, String url) {
        assertEquals(contentType + " " + url, kind, MediaKind.of(contentType, url));
    }

    @Test
    public void theContentTypeDecides() {
        assertKind(MediaKind.IMAGE, "image/webp", "https://a.test/picture");
        assertKind(MediaKind.GIF, "image/gif", "https://a.test/picture.png");
        assertKind(MediaKind.VIDEO, "video/webm; codecs=vp9", "https://a.test/clip");
    }

    @Test
    public void otherwiseTheFileNameDoes() {
        assertKind(MediaKind.IMAGE, null, "https://a.test/a/B.JPEG?width=20");
        assertKind(MediaKind.IMAGE, "text/html", "https://a.test/a.avif");
        assertKind(MediaKind.GIF, "", "https://a.test/a.gif#x");
        assertKind(MediaKind.VIDEO, "application/octet-stream", "https://a.test/a.MP4");
        assertKind(MediaKind.VIDEO, null, "https://i.imgur.com/AbC.gifv");
        assertKind(MediaKind.IMAGE, null, "https://home.test/api/v3/image_proxy?url=https%3A%2F%2Fb.test%2Fb.png%3Fx%3D1");
    }

    @Test
    public void everythingElseIsAPage() {
        assertKind(MediaKind.NONE, "text/html", "https://a.test/article");
        assertKind(MediaKind.NONE, "image/svg+xml", "https://a.test/logo.svg");
        assertKind(MediaKind.NONE, null, "https://a.test/mp4");
        assertKind(MediaKind.NONE, null, "https://a.test/?file=a.png");
        assertKind(MediaKind.NONE, null, "");
        assertKind(MediaKind.NONE, null, null);
    }
}
