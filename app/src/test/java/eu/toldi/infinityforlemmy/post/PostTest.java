package eu.toldi.infinityforlemmy.post;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import eu.toldi.infinityforlemmy.media.MediaLink;

public class PostTest {
    private static JSONObject view() throws JSONException {
        JSONObject post = new JSONObject().put("id", 1).put("name", "Post").put("ap_id", "https://a.test/post/1")
                .put("url", "https://www.redgifs.com/watch/abc");
        return new JSONObject().put("post", post)
                .put("creator", new JSONObject().put("id", 2).put("name", "alice").put("actor_id", "https://a.test/u/alice"))
                .put("community", new JSONObject().put("id", 3).put("name", "art").put("actor_id", "https://b.test/c/art"))
                .put("counts", new JSONObject().put("upvotes", 1).put("downvotes", 0).put("comments", 2));
    }

    @Test
    public void aCopyLeadsItsOwnLife() throws JSONException {
        Post post = ParsePost.parseBasicData(view());
        Post copy = post.copy();
        copy.setSaved(true);
        copy.setVoteType(1);
        copy.setNewComments(5);
        assertFalse(post.isSaved());
        assertEquals(0, post.getVoteType());
        assertEquals(0, post.getNewComments());
        assertEquals(post, copy);
    }

    @Test
    public void anUpdateTakesOverWhatOthersAndTheUserHaveChanged() throws JSONException {
        Post post = ParsePost.parseBasicData(view());
        JSONObject newer = view().put("saved", true).put("read", true).put("hidden", true).put("my_vote", 1);
        newer.getJSONObject("post").put("name", "Changed").put("body", "Text").put("nsfw", true).put("locked", true)
                .put("updated", "2026-01-02T03:04:05Z").put("removed", true).put("deleted", true);
        newer.getJSONObject("counts").put("upvotes", 7).put("comments", 9);
        newer.getJSONObject("creator").put("banned", true);
        post.update(ParsePost.parseBasicData(newer.put("unread_comments", 7)));
        assertEquals("Changed", post.getTitle());
        assertEquals("Text", post.getSelfText());
        assertEquals(6, post.getUpvotes());
        assertEquals(1, post.getVoteType());
        assertEquals(9, post.getNComments());
        assertEquals(7, post.getNewComments());
        assertTrue(post.isSaved() && post.isRead() && post.isHidden() && post.isMarkedAsNSFW() && post.isLocked()
                && post.isRemoved() && post.isDeleted() && post.isAuthorBanned() && post.getEditedTimeMillis() > 0);
    }

    @Test
    public void whatThisDeviceFoundOutStaysUntilTheLinkChanges() throws JSONException {
        Post post = ParsePost.parseBasicData(view());
        assertNull(post.getVideoUrl());
        post.setVideoUrl("https://media.test/abc.mp4");
        post.getPreviews().add(new Post.Preview("https://media.test/abc.jpg", 0, 0));

        post.update(ParsePost.parseBasicData(view()));
        assertEquals("https://media.test/abc.mp4", post.getVideoUrl());
        assertEquals(1, post.getPreviews().size());

        JSONObject changed = view();
        changed.getJSONObject("post").put("url", "https://www.redgifs.com/watch/other");
        post.update(ParsePost.parseBasicData(changed));
        assertNull(post.getVideoUrl());
        assertEquals(new MediaLink.Page(MediaLink.Website.REDGIFS, "other"), post.getVideoPage());
        assertTrue(post.getPreviews().isEmpty());
    }
}
