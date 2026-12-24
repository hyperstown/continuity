package eu.toldi.infinityforlemmy.post;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.json.JSONException;
import org.junit.Test;

public class VideoLookupTest {
    @Test
    public void redgifsVideosAreTakenInTheBestQualityWithSound() throws JSONException {
        assertEquals("https://media.test/A.mp4", VideoLookup.readRedgifs(
                "{\"gif\":{\"urls\":{\"sd\":\"https://media.test/A-mobile.mp4\",\"hd\":\"https://media.test/A.mp4\"}}}").address);
        assertEquals("https://media.test/A.mp4", VideoLookup.readRedgifs(
                "{\"gif\":{\"urls\":{\"hd\":\"https://media.test/A-silent.mp4?x=1\"}}}").address);
        assertEquals("https://media.test/A-mobile.mp4", VideoLookup.readRedgifs(
                "{\"gif\":{\"urls\":{\"sd\":\"https://media.test/A-mobile.mp4\"}}}").address);
        assertThrows(JSONException.class, () -> VideoLookup.readRedgifs("{\"gif\":{\"urls\":{}}}"));
    }

    @Test
    public void streamableVideosFallBackToTheSmallFile() throws JSONException {
        VideoLookup.Video video = VideoLookup.readStreamable("{\"title\":\"A cat\",\"files\":"
                + "{\"mp4\":{\"url\":\"https://media.test/a.mp4\"},\"mp4-mobile\":{\"url\":\"https://media.test/small.mp4\"}}}");
        assertEquals("https://media.test/a.mp4", video.address);
        assertEquals("A cat", video.title);
        video = VideoLookup.readStreamable("{\"title\":null,\"files\":{\"mp4\":{\"url\":null},\"mp4-mobile\":{\"url\":\"//media.test/small.mp4\"}}}");
        assertEquals("https://media.test/small.mp4", video.address);
        assertEquals("", video.title);
        assertThrows(JSONException.class, () -> VideoLookup.readStreamable("{\"title\":\"\",\"files\":{}}"));
    }
}
