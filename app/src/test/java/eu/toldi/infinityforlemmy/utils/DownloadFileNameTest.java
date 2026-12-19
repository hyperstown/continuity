package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DownloadFileNameTest {
    private static void assertResolves(String expectedName, String expectedType, String fileName, String defaultType,
                                       String contentType) {
        DownloadFileName resolved = DownloadFileName.resolve(fileName, defaultType, contentType);
        assertEquals(expectedName, resolved.name);
        assertEquals(expectedType, resolved.mimeType);
    }

    @Test
    public void urlNamesLeaveOutTheQuery() {
        assertEquals("clip.mp4", DownloadFileName.fromUrl("https://example.org/media/clip.mp4?token=abc", "x"));
        assertEquals("abc.webp", DownloadFileName.fromUrl(
                "https://lemmy.example/pictrs/image/abc.webp?format=jpg&thumbnail=256", "x"));
    }

    @Test
    public void imageProxyNamesComeFromTheProxiedUrl() {
        assertEquals("cat.png", DownloadFileName.fromUrl(
                "https://lemmy.example/api/v3/image_proxy?url=https%3A%2F%2Fother.example%2Fimg%2Fcat.png%3Fs%3D1", "x"));
        assertEquals("cat.png", DownloadFileName.fromUrl(
                "https://lemmy.example/api/v4/image/proxy?url=https%3A%2F%2Fother.example%2Fcat.png", "x"));
    }

    @Test
    public void urlsWithoutANameUseTheFallback() {
        assertEquals("image.jpg", DownloadFileName.fromUrl("https://example.org/", "image.jpg"));
        assertEquals("image.jpg", DownloadFileName.fromUrl("not a url", "image.jpg"));
        assertEquals("image.jpg", DownloadFileName.fromUrl(null, "image.jpg"));
        assertEquals("a_b.png", DownloadFileName.fromUrl("https://example.org/a%2Fb.png", "x"));
    }

    @Test
    public void theServerTypeDecidesTheExtension() {
        assertResolves("sample-12.png", "image/png", "sample-12.jpg", "image/jpeg", "image/png");
        assertResolves("abc.jpg", "image/jpeg", "abc.webp", "image/jpeg", "image/jpeg; charset=binary");
        assertResolves("photo.jpeg", "image/jpeg", "photo.JPEG", "image/jpeg", "image/jpg");
        assertResolves("clip.webm", "video/webm", "clip.mp4", "video/mp4", "video/webm");
    }

    @Test
    public void unknownServerTypesFallBackToTheName() {
        assertResolves("cat.png", "image/png", "cat.png", "image/jpeg", "application/octet-stream");
        assertResolves("cat.png", "image/png", "cat.png", "image/jpeg", "text/html");
        assertResolves("cat.png", "image/png", "cat.png", "image/jpeg", null);
    }

    @Test
    public void videosNamedAfterAnImageAreSavedAsVideos() {
        assertResolves("sample-12.mp4", "video/mp4", "sample-12.gif", "video/mp4", null);
        assertResolves("clip.mp4", "video/mp4", "clip", "video/mp4", null);
    }

    @Test
    public void namesWithoutAMediaExtensionGetOne() {
        assertResolves("image_proxy.jpg", "image/jpeg", "image_proxy", "image/jpeg", null);
        assertResolves("Dr. Who.gif", "image/gif", "Dr. Who", "image/gif", null);
        assertResolves("name.png", "image/png", "name.", "image/jpeg", "image/png");
        assertResolves("download.jpg", "image/jpeg", "", "image/jpeg", null);
        assertResolves("https___x_a.png", "image/png", "https://x/a.png", "image/jpeg", null);
    }

    @Test
    public void videoTypesAreVideos() {
        assertTrue(DownloadFileName.resolve("a.mp4", "video/mp4", null).isVideo());
        assertFalse(DownloadFileName.resolve("a.gif", "video/mp4", "image/gif").isVideo());
    }
}
