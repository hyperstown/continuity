package eu.toldi.infinityforlemmy.blocks;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import eu.toldi.infinityforlemmy.post.ParsePost;
import eu.toldi.infinityforlemmy.post.Post;

public class BlockTest {
    private static Block block(Block.Kind kind, int id, String fullName) {
        return new Block("me@home.test", kind, id, null, fullName, null);
    }

    @Test
    public void aBlockCoversTheThingsOfWhatIsBlocked() throws JSONException {
        Post post = ParsePost.parseBasicData(new JSONObject()
                .put("post", new JSONObject().put("id", 1).put("name", "Post").put("ap_id", "https://a.test/post/1"))
                .put("creator", new JSONObject().put("id", 2).put("name", "alice").put("actor_id", "https://a.test/u/alice"))
                .put("community", new JSONObject().put("id", 3).put("name", "art").put("actor_id", "https://b.test/c/art"))
                .put("counts", new JSONObject().put("upvotes", 1).put("downvotes", 0).put("comments", 2)));
        assertTrue(block(Block.Kind.COMMUNITY, 3, "art@b.test").covers(post));
        assertFalse(block(Block.Kind.COMMUNITY, 2, "other@b.test").covers(post));
        assertTrue(block(Block.Kind.USER, 2, "alice@a.test").covers(post));
        assertFalse(block(Block.Kind.USER, 3, "bob@a.test").covers(post));
        assertTrue(block(Block.Kind.INSTANCE, 9, "b.test").covers(post));
        // The author's instance does not count.
        assertFalse(block(Block.Kind.INSTANCE, 8, "a.test").covers(post));
    }
}
