package eu.toldi.infinityforlemmy.post.row;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import eu.toldi.infinityforlemmy.network.VideoFrame;
import eu.toldi.infinityforlemmy.post.ParsePost;
import eu.toldi.infinityforlemmy.post.Post;

public class PictureTest {
    private static final String IMAGE = "https://a.test/pictrs/image/whole.png";
    private static final String SMALL = "https://a.test/pictrs/image/small.webp";

    private static Post post(String url, String thumbnail) throws JSONException {
        JSONObject post = new JSONObject().put("id", 1).put("name", "Post").put("ap_id", "https://a.test/post/1")
                .put("url", url).put("thumbnail_url", thumbnail);
        return ParsePost.parseBasicData(new JSONObject().put("post", post)
                .put("creator", new JSONObject().put("id", 2).put("name", "alice").put("actor_id", "https://a.test/u/alice"))
                .put("community", new JSONObject().put("id", 3).put("name", "art").put("actor_id", "https://b.test/c/art"))
                .put("counts", new JSONObject().put("upvotes", 1).put("downvotes", 0).put("comments", 2)));
    }

    private static List<Object> sources(Post post, boolean isSmall, boolean savesData, boolean isBlurred, boolean plays) {
        Picture picture = Picture.Companion.of(post, isSmall, savesData, isBlurred, plays);
        return picture == null ? Collections.emptyList() : picture.getSources();
    }

    @Test
    public void aLargePictureIsThePictureItself() throws JSONException {
        List<Object> sources = sources(post(IMAGE, SMALL), false, false, false, true);
        assertEquals(Arrays.asList(IMAGE + "?format=webp", IMAGE, SMALL), sources);
        // The preview is there already, so that nothing is loaded from elsewhere to show a blurred picture.
        assertEquals(SMALL, sources(post(IMAGE, SMALL), false, true, false, true).get(0));
        assertEquals(SMALL, sources(post(IMAGE, SMALL), false, false, true, true).get(0));
        assertEquals(IMAGE + "?format=webp&thumbnail=512", sources(post(IMAGE, null), false, true, false, true).get(0));
    }

    @Test
    public void nextToTheTitleASmallPictureIsEnough() throws JSONException {
        assertEquals(Arrays.asList(SMALL + "?format=webp&thumbnail=256", SMALL, IMAGE),
                sources(post(IMAGE, SMALL), true, false, false, true));
        String elsewhere = "https://b.test/a.png";
        assertEquals(Collections.singletonList(elsewhere), sources(post(elsewhere, null), true, false, false, true));
    }

    @Test
    public void aGifIsOnlyLoadedToMove() throws JSONException {
        String gif = "https://a.test/a.gif";
        assertEquals(Arrays.asList(gif, SMALL), sources(post(gif, SMALL), false, false, false, true));
        assertEquals(Arrays.asList(SMALL, gif), sources(post(gif, SMALL), false, false, false, false));
        assertTrue(Picture.Companion.of(post(gif, SMALL), false, false, false, true).isMoving());
        assertFalse(Picture.Companion.of(post(gif, SMALL), true, false, false, true).isMoving());
    }

    @Test
    public void theFirstPictureOfAVideoTakesThePlaceOfItsThumbnail() throws JSONException {
        String video = "https://a.test/a.mp4";
        assertEquals(Collections.singletonList(SMALL), sources(post(video, SMALL), false, false, false, false));
        assertEquals(Collections.singletonList(new VideoFrame(video)), sources(post(video, null), false, false, false, false));
        assertNull(Picture.Companion.of(post(video, null), false, true, false, false));
        // Only its page is known yet.
        assertNull(Picture.Companion.of(post("https://redgifs.com/watch/abc", null), false, false, false, false));
    }

    @Test
    public void aLinkWithoutThumbnailHasNoPicture() throws JSONException {
        assertNull(Picture.Companion.of(post("https://a.test/page", null), false, false, false, true));
        assertEquals(Collections.singletonList(SMALL), sources(post("https://a.test/page", SMALL), false, false, false, true));
    }
}
