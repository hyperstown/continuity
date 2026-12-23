package eu.toldi.infinityforlemmy.comment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class ParseCommentTest {
    private static Comment comment(String path, String more, int upvotes, String vote) throws Exception {
        return ParseComment.parseSingleComment(new JSONObject("{\"comment\":{\"id\":9,\"creator_id\":7,\"post_id\":5,"
                + "\"content\":\"Hi\",\"removed\":false,\"published\":\"2023-06-01T10:00:00Z\",\"deleted\":false,"
                + "\"ap_id\":\"https://other.test/comment/9\",\"local\":false,\"path\":\"" + path + "\"" + more + "},"
                + "\"creator\":{\"id\":7,\"name\":\"bob\",\"display_name\":null,\"avatar\":null,\"actor_id\":\"https://other.test/u/bob\"},"
                + "\"post\":{\"id\":5,\"name\":\"Tea & more\",\"creator_id\":7},"
                + "\"community\":{\"id\":3,\"name\":\"tea\",\"actor_id\":\"https://home.test/c/tea\"},"
                + "\"counts\":{\"upvotes\":" + upvotes + ",\"downvotes\":1,\"child_count\":2},\"saved\":false" + vote + "}"));
    }

    @Test
    public void readsAComment() throws Exception {
        Comment comment = comment("0.4.9", "", 3, "");
        assertEquals("bob", comment.getAuthorName());
        assertEquals("bob@other.test", comment.getAuthorQualifiedName());
        assertEquals("", comment.getAuthorIconUrl());
        assertEquals("tea@home.test", comment.getCommunityQualifiedName());
        assertEquals("Tea & more", comment.getPostTitle());
        assertEquals(1685613600000L, comment.getCommentTimeMillis());
        assertEquals(1, comment.getDepth());
        assertEquals(Integer.valueOf(4), comment.getParentId());
        assertEquals(2, comment.getChildCount());
        assertTrue(comment.isSubmitter());
        assertNull(comment("0.9", "", 3, "").getParentId());
    }

    @Test
    public void knowsWhetherACommentWasEdited() throws Exception {
        assertFalse(comment("0.9", "", 3, "").isEdited());
        assertFalse(comment("0.9", ",\"updated\":null", 3, "").isEdited());
        Comment edited = comment("0.9", ",\"updated\":\"2023-06-01T11:00:00Z\"", 3, "");
        assertTrue(edited.isEdited());
        assertEquals(1685617200000L, edited.getEditedTimeMillis());
    }

    @Test
    public void theOwnVoteIsNotPartOfTheCounts() throws Exception {
        Comment comment = comment("0.9", "", 3, ",\"my_vote\":1");
        assertEquals(Comment.VOTE_TYPE_UPVOTE, comment.getVoteType());
        assertEquals(2, comment.getUpvotes());
        assertEquals(1, comment.getDownvotes());
    }

    @Test
    public void aCommentBelongsToAFullName() throws Exception {
        Comment comment = comment("0.9", "", 3, "");
        assertTrue(comment.isBy("bob@other.test"));
        assertFalse(comment.isBy("bob@home.test"));
        assertFalse(comment.isBy(null));
    }

    @Test
    public void takesOverWhatHasChanged() throws Exception {
        Comment comment = comment("0.9", "", 3, "");
        assertTrue(comment.isUpToDate(comment("0.9", "", 3, "")));
        Comment newer = comment("0.9", ",\"updated\":\"2023-06-01T11:00:00Z\"", 8, ",\"my_vote\":-1");
        assertFalse(comment.isUpToDate(newer));
        comment.update(newer);
        assertTrue(comment.isUpToDate(newer));
        assertTrue(comment.isEdited());
        assertEquals(8, comment.getUpvotes());
        assertEquals(Comment.VOTE_TYPE_DOWNVOTE, comment.getVoteType());
    }
}
