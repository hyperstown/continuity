package eu.toldi.infinityforlemmy.composer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Map;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.post.ParsePost;
import eu.toldi.infinityforlemmy.post.Post;

public class PostFormTest {
    private static final String PICTURE = "https://home.test/pictrs/image/cat.png";

    private static PostForm form(int postId, String title, String link, String text) {
        return new PostForm(postId, "tea@home.test", title, link, "", "", text, false, null);
    }

    private static String repeat(int times) {
        return new String(new char[times]).replace('\0', 'a');
    }

    private static Post post(String title, String url, String body) throws JSONException {
        JSONObject post = new JSONObject().put("id", 5).put("name", title).put("ap_id", "https://home.test/post/5")
                .put("published", "2026-01-01T10:00:00Z").put("language_id", 37).put("nsfw", true);
        if (url != null) {
            post.put("url", url).put("thumbnail_url", "https://home.test/pictrs/image/small.png").put("alt_text", "A cat");
        }
        if (body != null) {
            post.put("body", body);
        }
        JSONObject person = new JSONObject().put("id", 1).put("name", "bob").put("actor_id", "https://home.test/u/bob");
        JSONObject community = new JSONObject().put("id", 2).put("name", "tea").put("title", "Tea").put("actor_id", "https://home.test/c/tea");
        return ParsePost.parseBasicData(new JSONObject().put("post", post).put("creator", person).put("community", community)
                .put("counts", new JSONObject().put("upvotes", 1).put("downvotes", 0).put("comments", 0)));
    }

    @Test
    public void linksAreRecognized() {
        assertEquals("", form(0, "Title", " ", "").getAddress());
        assertEquals("https://example.org/page", form(0, "Title", " https://example.org/page ", "").getAddress());
        assertEquals("https://example.org/page", form(0, "Title", "example.org/page", "").getAddress());
        assertEquals("magnet:?xt=urn:btih:5", form(0, "Title", "magnet:?xt=urn:btih:5", "").getAddress());
        assertNull(form(0, "Title", "example", "").getAddress());
        assertNull(form(0, "Title", "two words.org", "").getAddress());
        assertNull(form(0, "Title", "ftp://example.org", "").getAddress());
    }

    @Test
    public void problemsAreFoundBeforeTheInstanceDoes() {
        assertNull(form(0, "Tea", "", "").findProblem());
        assertEquals(R.string.title_required, (int) form(0, "  ", "", "").findProblem());
        assertEquals(R.string.post_title_too_short, (int) form(0, " Te ", "", "").findProblem());
        assertNull(form(0, repeat(200) + "\n", "", "").findProblem());
        assertEquals(R.string.post_title_too_long, (int) form(0, repeat(201), "", "").findProblem());
        // One character for Lemmy, but two for Java.
        assertNull(form(0, repeat(199) + "🍵", "", "").findProblem());
        assertEquals(R.string.post_link_invalid, (int) form(0, "Tea", "nothing", "").findProblem());
        assertEquals(R.string.post_text_too_long, (int) form(0, "Tea", "", repeat(50_001)).findProblem());
        assertEquals(R.string.select_a_community,
                (int) new PostForm(0, "", "Tea", "", "", "", "", false, null).findProblem());
    }

    @Test
    public void newPostsOnlySendWhatThereIs() {
        Map<String, Object> request = form(0, " Tea\ntime ", "", "").toRequest(7);
        assertEquals("Tea time", request.get("name"));
        assertEquals(7, request.get("community_id"));
        assertEquals(false, request.get("nsfw"));
        assertEquals(3, request.size());

        request = new PostForm(0, "tea@home.test", "Tea", PICTURE, "A cup", "", "Text", true, 37).toRequest(7);
        assertEquals(PICTURE, request.get("url"));
        assertEquals("A cup", request.get("alt_text"));
        assertEquals("Text", request.get("body"));
        assertEquals(37, request.get("language_id"));
        assertFalse(request.containsKey("custom_thumbnail"));
    }

    @Test
    public void changesRemoveWhatIsEmpty() {
        Map<String, Object> request = new PostForm(5, "tea@home.test", "Tea", "", "A cup", "", "", false, null).toRequest(0);
        assertEquals(5, request.get("post_id"));
        assertFalse(request.containsKey("community_id"));
        assertEquals("", request.get("url"));
        assertEquals("", request.get("body"));
        // Without a picture, there is nothing to describe.
        assertEquals("", request.get("alt_text"));
    }

    @Test
    public void changesBeginWithThePostAsItIs() throws JSONException {
        PostForm form = PostForm.edit(post("Cat", PICTURE, "Look"));
        assertEquals(new PostForm(5, "tea@home.test", "Cat", PICTURE, "A cat", "https://home.test/pictrs/image/small.png", "Look", true, null), form);
        // Otherwise the instance would look for another one.
        assertEquals("https://home.test/pictrs/image/small.png", form.toRequest(0).get("custom_thumbnail"));

        // This picture is a part of the text and not the link.
        form = PostForm.edit(post("Cat", null, "![A cat](" + PICTURE + ")"));
        assertEquals("", form.getLink());
        assertEquals("", form.getAltText());
    }

    @Test
    public void crosspostsNameTheirOrigin() throws JSONException {
        PostForm form = PostForm.crosspost(post("Cat", PICTURE, "Look\n\nat it"));
        assertTrue(form.isNew());
        assertEquals("", form.getCommunity());
        assertEquals("Cat", form.getTitle());
        assertEquals(PICTURE, form.getLink());
        assertEquals(37, (int) form.getLanguageId());
        assertEquals("cross-posted from: https://home.test/post/5\n\n> Look\n> \n> at it", form.getText());
        assertEquals("cross-posted from: https://home.test/post/5", PostForm.crosspost(post("Cat", PICTURE, null)).getText());
        // The origin of another one stays the origin.
        String crosspost = "cross-posted from: https://other.test/post/8\n\n> First\n> Second";
        assertEquals(crosspost, PostForm.crosspost(post("Cat", null, crosspost + "\n\nMy own words")).getText());
    }

    @Test
    public void sharedTextsFindTheirPlace() {
        String magnet = "magnet:?xt=urn:btih:5&dn=Tea&tr=https://example.org/announce";
        assertEquals(magnet, PostForm.share(magnet, null).getLink());
        PostForm form = PostForm.share("https://example.org/page", "A page");
        assertEquals("https://example.org/page", form.getLink());
        assertEquals("A page", form.getTitle());
        assertEquals("", form.getText());

        form = PostForm.share("Tea is good: https://example.org/tea.", null);
        assertEquals("https://example.org/tea", form.getLink());
        assertEquals("Tea is good:", form.getTitle());

        form = PostForm.share("Tea, see https://example.org/tea, is good", null);
        assertEquals("https://example.org/tea", form.getLink());
        assertEquals("Tea, see is good", form.getTitle());

        form = PostForm.share("Tea (https://example.org/tea)", null);
        assertEquals("https://example.org/tea", form.getLink());
        assertEquals("Tea", form.getTitle());
        assertEquals("https://example.org/Tea_(drink)", PostForm.share("https://example.org/Tea_(drink)", null).getLink());

        form = PostForm.share("A thought\nabout tea", null);
        assertEquals("", form.getLink());
        assertEquals("A thought\nabout tea", form.getText());

        form = PostForm.share("https://a.test and https://b.test", "Two");
        assertEquals("", form.getLink());
        assertEquals("https://a.test and https://b.test", form.getText());
    }

    @Test
    public void draftsKeepEverything() throws JSONException {
        PostForm form = new PostForm(5, "tea@home.test", "Cat", PICTURE, "A cat", "https://home.test/small.png", "Look", true, 37);
        assertEquals(form, PostForm.fromJson(new JSONObject(form.toJson().toString())));
        assertEquals(form(0, "", "", ""), PostForm.fromJson(new JSONObject(form(0, "", "", "").toJson().toString())));
        assertTrue(form(0, " ", "", "\n").isEmpty());
        assertFalse(form(0, "a", "", "").isEmpty());
    }

    private static PostForm typed(PostType type, String link) {
        return new PostForm(0, "tea@other.test", "A title", link, "", "", "", false, null, type);
    }

    @Test
    public void whatThePostIsAboutHasToBeThere() {
        assertNull(typed(PostType.TEXT, "").findProblem());
        assertNull(typed(null, "").findProblem());
        assertEquals(R.string.post_link_missing, (int) typed(PostType.LINK, " ").findProblem());
        assertEquals(R.string.post_media_missing, (int) typed(PostType.MEDIA, "").findProblem());
        assertNull(typed(PostType.LINK, "example.org/page").findProblem());
        assertNull(typed(PostType.MEDIA, "https://home.test/pictrs/image/a.jpeg").findProblem());
    }

    @Test
    public void draftsRememberTheirType() throws Exception {
        for (PostType type : PostType.values()) {
            assertEquals(type, PostForm.fromJson(typed(type, "").toJson()).getType());
        }
        assertNull(PostForm.fromJson(typed(null, "").toJson()).getType());
        assertNull("From a version that did not have them", PostForm.fromJson(new JSONObject("{\"title\": \"A title\"}")).getType());
    }

    @Test
    public void theTypeOfAnOlderDraftIsSeenFromItsLink() {
        assertEquals(PostType.TEXT, typed(null, " ").guessType());
        assertEquals(PostType.LINK, typed(null, "https://example.org/page").guessType());
        assertEquals(PostType.MEDIA, typed(null, "https://example.org/cat.png").guessType());
        assertEquals("Whatever instances call their files", PostType.MEDIA, typed(null, "https://home.test/pictrs/image/a.jxl").guessType());
    }

    @Test
    public void aDraftIsKnownByItsFirstWords() {
        assertEquals("A title", typed(null, "").getSummary());
        assertEquals("https://example.org", new PostForm(0, "", " ", "https://example.org", "", "", "", false, null, null).getSummary());
        PostForm wordy = new PostForm(0, "", "", "", "", "", "First line " + "x".repeat(100) + "\nSecond line", false, null, null);
        assertEquals("First line " + "x".repeat(49) + "…", wordy.getSummary());
    }
}
