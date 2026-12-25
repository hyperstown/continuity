package eu.toldi.infinityforlemmy.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.json.JSONException;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import eu.toldi.infinityforlemmy.utils.MediaKind;

public class MediaLookupTest {
    private static String readRedgifs(String addresses) throws JSONException {
        return MediaLookup.readRedgifs("a", "{\"gif\":{\"urls\":" + addresses + "}}").media.get(0).getAddress();
    }

    @Test
    public void redgifsVideosAreTakenInTheBestQualityWithSound() throws JSONException {
        assertEquals("https://media.test/A.mp4", readRedgifs("{\"sd\":\"https://media.test/A-mobile.mp4\",\"hd\":\"https://media.test/A.mp4\"}"));
        assertEquals("https://media.test/A.mp4", readRedgifs("{\"hd\":\"https://media.test/A-silent.mp4?x=1\"}"));
        assertEquals("https://media.test/A-mobile.mp4", readRedgifs("{\"sd\":\"https://media.test/A-mobile.mp4\"}"));
        assertThrows(JSONException.class, () -> readRedgifs("{}"));
    }

    @Test
    public void streamableVideosFallBackToTheSmallFile() throws JSONException {
        MediaLookup.Found found = MediaLookup.readStreamable("ab12", "{\"title\":\"A cat\",\"files\":"
                + "{\"mp4\":{\"url\":\"https://media.test/a.mp4\"},\"mp4-mobile\":{\"url\":\"https://media.test/small.mp4\"}}}");
        assertEquals("A cat", found.title);
        assertEquals(Collections.singletonList(new Media("https://media.test/a.mp4", MediaKind.VIDEO, "Streamable-ab12.mp4", "")), found.media);
        found = MediaLookup.readStreamable("ab12", "{\"title\":null,\"files\":{\"mp4\":{\"url\":null},\"mp4-mobile\":{\"url\":\"//media.test/small.mp4\"}}}");
        assertEquals("https://media.test/small.mp4", found.media.get(0).getAddress());
        assertEquals("", found.title);
        assertThrows(JSONException.class, () -> MediaLookup.readStreamable("ab12", "{\"title\":\"\",\"files\":{}}"));
    }

    @Test
    public void imgurAlbumsHavePicturesAndVideos() throws JSONException {
        MediaLookup.Found found = MediaLookup.readImgur("{\"data\":{\"id\":\"AlB\",\"title\":\"Cats\",\"images\":["
                + "{\"id\":\"one\",\"title\":\"First\",\"description\":\"A cat\",\"type\":\"image/png\",\"link\":\"https://i.imgur.test/one.png\"},"
                + "{\"id\":\"two\",\"title\":null,\"description\":null,\"type\":\"image/gif\",\"link\":\"https://i.imgur.test/two.gif\","
                + "\"mp4\":\"https://i.imgur.test/two.mp4\"}]}}");
        assertEquals("Cats", found.title);
        assertEquals(Arrays.asList(new Media("https://i.imgur.test/one.png", MediaKind.IMAGE, "imgur-one.jpg", "First\nA cat"),
                new Media("https://i.imgur.test/two.mp4", MediaKind.VIDEO, "imgur-two.mp4", "")), found.media);
        assertThrows(JSONException.class, () -> MediaLookup.readImgur("{\"data\":{\"id\":\"AlB\",\"title\":\"Cats\",\"images\":[]}}"));
    }

    @Test
    public void imgursGalleryAlsoHasSinglePictures() throws JSONException {
        MediaLookup.Found found = MediaLookup.readImgur(
                "{\"data\":{\"id\":\"one\",\"title\":\"First\",\"description\":\"A cat\",\"link\":\"https://i.imgur.test/one.png\"}}");
        assertEquals("First", found.title);
        assertEquals(Collections.singletonList(new Media("https://i.imgur.test/one.png", MediaKind.IMAGE, "imgur-one.jpg", "A cat")), found.media);
    }
}
