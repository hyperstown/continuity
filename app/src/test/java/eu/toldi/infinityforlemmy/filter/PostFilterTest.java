package eu.toldi.infinityforlemmy.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.function.Consumer;

import eu.toldi.infinityforlemmy.post.ParsePost;
import eu.toldi.infinityforlemmy.post.Post;

public class PostFilterTest {
    private static Post post(String title, String url, int score, int comments) {
        try {
            JSONObject view = new JSONObject("{\"post\":{\"id\":1,\"ap_id\":\"https://a.test/post/1\",\"published\":\"2026-01-01T00:00:00Z\","
                    + "\"nsfw\":false,\"locked\":false,\"featured_community\":false,\"featured_local\":false,\"removed\":false,\"deleted\":false},"
                    + "\"creator\":{\"id\":2,\"name\":\"bob\",\"actor_id\":\"https://b.test/u/bob\"},"
                    + "\"community\":{\"id\":3,\"name\":\"news\",\"actor_id\":\"https://a.test/c/news\",\"nsfw\":false},"
                    + "\"counts\":{\"score\":" + score + ",\"upvotes\":" + Math.max(score, 0) + ",\"downvotes\":" + Math.max(-score, 0)
                    + ",\"comments\":" + comments + "},\"read\":false,\"saved\":false,\"unread_comments\":0}");
            view.getJSONObject("post").put("name", title).putOpt("url", url);
            return ParsePost.parseBasicData(view);
        } catch (JSONException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean allows(Post post, Consumer<PostFilter> change) {
        PostFilter filter = new PostFilter();
        change.accept(filter);
        return filter.allows(post);
    }

    @Test
    public void aFilterWithoutConditionsLetsEverythingPass() {
        assertTrue(allows(post("Tea", null, -7, 0), filter -> { }));
    }

    @Test
    public void limitsCanBeBelowZero() {
        assertFalse(allows(post("Tea", null, -7, 0), filter -> filter.minScore = -5));
        assertTrue(allows(post("Tea", null, -5, 0), filter -> filter.minScore = -5));
        assertFalse(allows(post("Tea", null, 0, 0), filter -> filter.maxScore = -1));
        assertFalse(allows(post("Tea", null, 0, 3), filter -> filter.maxComments = 2));
        assertTrue(allows(post("Tea", null, 0, 3), filter -> filter.minComments = 3));
    }

    @Test
    public void listsLookAtTitleNamesAndWebsite() {
        Post post = post("Good Tea", "https://www.example.com/a", 1, 0);
        assertFalse(allows(post, filter -> filter.excludedWords = "coffee,tea"));
        assertTrue(allows(post, filter -> filter.requiredWords = "coffee,tea"));
        assertFalse(allows(post, filter -> filter.requiredWords = "coffee"));
        assertFalse(allows(post, filter -> filter.excludedPeople = "bob"));
        assertTrue(allows(post, filter -> filter.excludedPeople = "bob@a.test"));
        assertFalse(allows(post, filter -> filter.excludedCommunities = "news@a.test"));
        assertFalse(allows(post, filter -> filter.excludedCommunities = "*@a.test"));
        assertFalse(allows(post, filter -> filter.excludedWebsites = "example.com"));
        assertFalse(allows(post, filter -> filter.requiredWebsites = "other.test"));
        assertFalse(allows(post("Tea", null, 1, 0), filter -> filter.requiredWebsites = "other.test"));
    }

    @Test
    public void patternsLookAtTheTitle() {
        assertFalse(allows(post("Good Tea", null, 1, 0), filter -> filter.excludedPattern = "Tea$"));
        assertFalse(allows(post("Good Tea", null, 1, 0), filter -> filter.requiredPattern = "^Tea"));
        assertTrue(allows(post("Good Tea", null, 1, 0), filter -> filter.requiredPattern = "(unfinished"));
    }

    @Test
    public void typesCanBeLeftOut() {
        Post text = post("Tea", null, 1, 0);
        Post link = post("Tea", "https://example.com/a", 1, 0);
        assertFalse(allows(text, filter -> filter.exclude(PostFilter.Type.TEXT)));
        assertTrue(allows(link, filter -> filter.exclude(PostFilter.Type.TEXT)));
        assertTrue(allows(link, filter -> filter.allowOnlyType(link.getPostType())));
        assertFalse(allows(text, filter -> filter.allowOnlyType(link.getPostType())));
    }

    @Test
    public void addingKeepsWhatWasThere() {
        PostFilter filter = new PostFilter();
        filter.name = "Mine";
        filter.excludedCommunities = "news, cats";
        PostFilter additions = new PostFilter();
        additions.excludedCommunities = "Cats,tea@a.test";
        additions.excludedPeople = "bob@b.test";
        PostFilter changed = PostFilter.copyOf(filter);
        changed.add(additions);
        assertEquals("news, cats,tea@a.test", changed.excludedCommunities);
        assertEquals("bob@b.test", changed.excludedPeople);
        assertEquals("Mine", changed.name);
        assertEquals("news, cats", filter.excludedCommunities);
    }
}
