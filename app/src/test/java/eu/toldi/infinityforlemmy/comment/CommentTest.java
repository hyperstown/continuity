package eu.toldi.infinityforlemmy.comment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class CommentTest {
    /** @param more goes into the comment, such as ,"deleted":true */
    private static String view(String path, String more, String vote) {
        return "{\"comment\":{\"id\":9,\"creator_id\":7,\"post_id\":5,"
                + "\"content\":\"Hi\",\"removed\":false,\"published\":\"2023-06-01T10:00:00Z\",\"language_id\":37,"
                + "\"ap_id\":\"https://other.test/comment/9\",\"local\":false,\"path\":\"" + path + "\"" + more + "},"
                + "\"creator\":{\"id\":7,\"name\":\"bob\",\"display_name\":null,\"avatar\":null,\"actor_id\":\"https://other.test/u/bob\"},"
                + "\"post\":{\"id\":5,\"name\":\"Tea & more\",\"creator_id\":7,\"locked\":true},"
                + "\"community\":{\"id\":3,\"name\":\"tea\",\"actor_id\":\"https://home.test/c/tea\"},"
                + "\"counts\":{\"upvotes\":3,\"downvotes\":1,\"child_count\":2},\"creator_is_moderator\":true,\"saved\":false" + vote + "}";
    }

    private static Comment comment(String path, String more, String vote) throws JSONException {
        return Comment.read(new JSONObject(view(path, more, vote)));
    }

    @Test
    public void readsAComment() throws Exception {
        Comment comment = comment("0.4.9", "", "");
        assertEquals("bob", comment.getAuthor().getUsername());
        assertEquals("bob@other.test", comment.getAuthor().getQualifiedName());
        assertEquals("bob", comment.getAuthor().getDisplayName());
        assertEquals("", comment.getAuthor().getAvatar());
        assertEquals("tea@home.test", comment.getCommunity());
        assertEquals(5, comment.getPostId());
        assertEquals("Tea & more", comment.getPostTitle());
        assertEquals("Hi", comment.getText());
        assertEquals("https://other.test/comment/9", comment.getLink());
        assertEquals(1685613600000L, comment.getPublished());
        assertEquals(2, comment.getReplies());
        assertEquals(37, comment.getLanguage());
        assertTrue(comment.isPostLocked());
        assertTrue(comment.isByPostAuthor());
        assertTrue(comment.isByModerator());
        assertFalse(comment.isByAdmin());
        assertFalse(comment.isGone());
    }

    @Test
    public void knowsWhatItAnswers() throws Exception {
        Comment reply = comment("0.4.9", "", "");
        assertEquals(Arrays.asList(4, 9), reply.getPath());
        assertEquals(Integer.valueOf(4), reply.getParentId());
        assertEquals(1, reply.getDepth());
        Comment first = comment("0.9", "", "");
        assertNull(first.getParentId());
        assertEquals(0, first.getDepth());
    }

    @Test
    public void knowsWhenACommentWasEdited() throws Exception {
        assertEquals(0, comment("0.9", "", "").getEdited());
        assertEquals(0, comment("0.9", ",\"updated\":null", "").getEdited());
        assertEquals(1685617200000L, comment("0.9", ",\"updated\":\"2023-06-01T11:00:00Z\"", "").getEdited());
    }

    @Test
    public void nobodyCanReadWhatIsDeletedOrRemoved() throws Exception {
        assertTrue(comment("0.9", ",\"deleted\":true", "").isGone());
        Comment comment = comment("0.9", "", "");
        assertFalse(comment.isGone());
        assertFalse(comment.isDeleted());
        assertTrue(Comment.read(new JSONObject(view("0.9", "", "").replace("\"removed\":false", "\"removed\":true"))).isRemoved());
    }

    @Test
    public void countsTheOwnVote() throws Exception {
        Comment comment = comment("0.9", "", ",\"my_vote\":1");
        assertEquals(1, comment.getVote());
        assertEquals(3, comment.getUpvotes());
        assertEquals(2, comment.getScore());

        Comment against = comment.withVote(-1);
        assertEquals(-1, against.getVote());
        assertEquals(2, against.getUpvotes());
        assertEquals(2, against.getDownvotes());
        assertEquals(0, against.getScore());
        assertEquals(comment, against.withVote(1));

        Comment none = comment.withVote(0);
        assertEquals(2, none.getUpvotes());
        assertEquals(1, none.getDownvotes());
        assertEquals(none, none.withVote(0));
        // The one that it was made from stays as it was.
        assertEquals(3, comment.getUpvotes());
    }

    @Test
    public void aCommentBelongsToAFullName() throws Exception {
        Comment comment = comment("0.9", "", "");
        assertTrue(comment.isBy("bob@other.test"));
        assertTrue(comment.isBy("Bob@Other.test"));
        assertFalse(comment.isBy("bob@home.test"));
        assertFalse(comment.isBy(null));
    }

    @Test
    public void readsAnswers() throws Exception {
        assertEquals(9, Comment.readAnswer("{\"comment_view\":" + view("0.9", "", "") + "}").getId());
        List<Comment> comments = Comment.readList("{\"comments\":[" + view("0.9", "", "") + "," + view("0.4.9", "", "") + "]}");
        assertEquals(2, comments.size());
        assertEquals(1, comments.get(1).getDepth());
        assertTrue(Comment.readList("{\"comments\":[]}").isEmpty());
    }

    @Test(expected = JSONException.class)
    public void refusesAnythingElse() throws Exception {
        Comment.readAnswer("{\"comment_view\":{\"comment\":{\"id\":9}}}");
    }
}
