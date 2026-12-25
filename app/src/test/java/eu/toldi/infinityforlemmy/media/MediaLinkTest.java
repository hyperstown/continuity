package eu.toldi.infinityforlemmy.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import eu.toldi.infinityforlemmy.utils.MediaKind;
import okhttp3.HttpUrl;

public class MediaLinkTest {
    private static MediaLink read(String address) {
        return MediaLink.read(HttpUrl.get(address), null);
    }

    private static MediaLink page(MediaLink.Website website, String id) {
        return new MediaLink.Page(website, id);
    }

    @Test
    public void filesAreShownAsTheyAre() {
        assertEquals(new MediaLink.File(new Media("https://a.test/cat.png?x=1", MediaKind.IMAGE, "cat.png", "")), read("https://a.test/cat.png?x=1"));
        assertEquals(new MediaLink.File(new Media("https://a.test/cat.gif", MediaKind.GIF, "cat.gif", "")), read("https://a.test/cat.gif"));
        assertEquals(new MediaLink.File(new Media("https://a.test/cat.webm", MediaKind.VIDEO, "cat.webm", "")), read("https://a.test/cat.webm"));
        assertNull(read("https://a.test/cats"));
    }

    @Test
    public void theServerKnowsBetterThanTheAddress() {
        MediaLink link = MediaLink.read(HttpUrl.get("https://a.test/123"), "video/webm");
        assertEquals(new MediaLink.File(new Media("https://a.test/123", MediaKind.VIDEO, "123", "")), link);
        assertNull(MediaLink.read(HttpUrl.get("https://a.test/123"), "text/html"));
    }

    @Test
    public void imgurVideosHaveAnotherAddressThanTheirPage() {
        assertEquals(new MediaLink.File(new Media("https://i.imgur.com/AbC.mp4", MediaKind.VIDEO, "imgur-AbC.mp4", "")), read("https://i.imgur.com/AbC.gifv"));
        assertEquals(new MediaLink.File(new Media("https://i.imgur.com/AbC.mp4", MediaKind.VIDEO, "imgur-AbC.mp4", "")), read("https://i.imgur.com/AbC.mp4"));
    }

    @Test
    public void pagesOfImgurAreAlbumsOrPictures() {
        assertEquals(page(MediaLink.Website.IMGUR, "AbC"), read("https://imgur.com/AbC"));
        assertEquals(page(MediaLink.Website.IMGUR_ALBUM, "AbC"), read("https://imgur.com/a/AbC"));
        assertEquals(page(MediaLink.Website.IMGUR_ALBUM, "AbC"), read("https://m.imgur.com/album/AbC/"));
        assertEquals(page(MediaLink.Website.IMGUR_GALLERY, "AbC123"), read("https://imgur.com/gallery/funny-cat-AbC123"));
        assertNull(read("https://imgur.com/user/AbC"));
        assertNull(read("https://imgur.com/"));
        assertNull(read("https://notimgur.com/AbC"));
    }

    @Test
    public void imgurIdsFollowATitle() {
        assertEquals(page(MediaLink.Website.IMGUR, "AbC123"), read("https://imgur.com/funny-cat-AbC123"));
        assertEquals(page(MediaLink.Website.IMGUR, "odd-"), read("https://imgur.com/odd-"));
    }

    @Test
    public void streamableCodesAreFoundInAllItsAddresses() {
        for (String path : new String[]{"ab12", "ab12?src=share", "s/ab12/?src=share#t=1", "e/ab12", "o/ab12"}) {
            assertEquals(page(MediaLink.Website.STREAMABLE, "ab12"), read("https://streamable.com/" + path));
        }
        assertEquals(page(MediaLink.Website.STREAMABLE, "ab12"), read("https://www.streamable.com/ab12"));
        assertNull(read("https://streamable.com/"));
        assertNull(read("https://streamable.com/login/ab12"));
    }

    @Test
    public void onlyVideosOfRedgifsAreLookedUp() {
        assertEquals(page(MediaLink.Website.REDGIFS, "funnycat"), read("https://www.redgifs.com/watch/FunnyCat-large"));
        assertEquals(page(MediaLink.Website.REDGIFS, "funnycat"), read("https://v3.redgifs.com/ifr/funnycat"));
        assertNull(read("https://www.redgifs.com/users/funnycat"));
        assertEquals(new MediaLink.File(new Media("https://i.redgifs.com/i/funnycat.jpg", MediaKind.IMAGE, "funnycat.jpg", "")),
                read("https://i.redgifs.com/i/funnycat.jpg"));
    }
}
