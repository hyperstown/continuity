package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LemmyImageTest {
    @Test
    public void picturesOfAnInstanceAreAskedForInASmallFormat() {
        assertEquals("https://example.org/pictrs/image/a.png?format=webp",
                LemmyImage.compressed("https://example.org/pictrs/image/a.png"));
        assertEquals("https://example.org/pictrs/image/a.png?format=webp&thumbnail=96",
                LemmyImage.thumbnail("https://example.org/pictrs/image/a.png", LemmyImage.ICON));
    }

    @Test
    public void aProxiedAddressKeepsWhereThePictureComesFrom() {
        String proxied = "https://example.org/api/v3/image_proxy?url=https%3A%2F%2Fother.test%2Fa.png%3Fb%3D1%26c%3D2";
        assertEquals(proxied + "&format=webp", LemmyImage.compressed(proxied));
        assertEquals(proxied + "&format=webp&thumbnail=256", LemmyImage.thumbnail(proxied, LemmyImage.PREVIEW));
    }

    @Test
    public void anInstanceHasPicturesOfItsVideos() {
        assertEquals("https://example.org/pictrs/image/a.mp4?format=webp&thumbnail=640",
                LemmyImage.still("https://example.org/pictrs/image/a.mp4", LemmyImage.STILL));
        assertNull(LemmyImage.still("https://video.test/a.mp4", LemmyImage.STILL));
    }

    @Test
    public void picturesElsewhereStayAsTheyAre() {
        for (String address : new String[]{"https://i.imgur.com/a.png", "https://example.org/images/pictrs/image/a.png",
                "https://example.org/a.png?pictrs/image/", "not an address", ""}) {
            assertEquals(address, LemmyImage.compressed(address));
            assertEquals(address, LemmyImage.thumbnail(address, LemmyImage.ICON));
        }
    }

    @Test
    public void anAddressThatAlreadyAsksForAFormatStaysAsItIs() {
        for (String address : new String[]{"https://example.org/pictrs/image/a.png?format=jpg",
                "https://example.org/pictrs/image/a.png?thumbnail=96"}) {
            assertEquals(address, LemmyImage.compressed(address));
            assertEquals(address, LemmyImage.thumbnail(address, LemmyImage.PREVIEW));
        }
    }
}
