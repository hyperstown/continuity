package eu.toldi.infinityforlemmy.moderation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.APPOINT;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.BAN;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.BAN_FROM_INSTANCE;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.DISTINGUISH;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.LOCK;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.PIN;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.PIN_ON_INSTANCE;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.PURGE;
import static eu.toldi.infinityforlemmy.moderation.ModeratorAction.REMOVE;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import eu.toldi.infinityforlemmy.comment.Comment;
import eu.toldi.infinityforlemmy.post.ParsePost;

public class ModeratedContentTest {
    private static final long NOW = 1_000_000_000_000L;
    private static final Decision NOTHING_MORE = new Decision();

    /** @param more goes into the view, such as {"creator_banned_from_community":true} */
    private static JSONObject view(String more) throws JSONException {
        JSONObject view = new JSONObject(more)
                .put("post", new JSONObject().put("id", 1).put("name", "Title").put("ap_id", "https://a.test/post/1").put("creator_id", 41)
                        .put("locked", true))
                .put("community", new JSONObject().put("id", 8).put("name", "garden").put("actor_id", "https://a.test/c/garden"));
        JSONObject counts = new JSONObject().put("upvotes", 1).put("downvotes", 0).put("comments", 2).put("child_count", 0);
        JSONObject creator = new JSONObject().put("id", 41).put("name", "bob").put("actor_id", "https://b.test/u/bob");
        return view.put("counts", counts).put("creator", view.has("creator") ? view.getJSONObject("creator").put("id", 41)
                .put("name", "bob").put("actor_id", "https://b.test/u/bob") : creator);
    }

    private static ModeratedContent post(String more, boolean isOwn) throws JSONException {
        return ModeratedContent.of(ParsePost.parseBasicData(view(more)), isOwn);
    }

    private static ModeratedContent comment(String more, boolean isOwn) throws JSONException {
        JSONObject view = view(more).put("comment", new JSONObject().put("id", 5).put("path", "0.5").put("content", "Reply")
                .put("published", "2026-01-01T00:00:00Z").put("ap_id", "https://a.test/comment/5"));
        return ModeratedContent.Companion.of(Comment.read(view), isOwn);
    }

    @Test
    public void everyoneGetsWhatTheyCanDo() throws JSONException {
        assertEquals(List.of(REMOVE, LOCK, PIN, BAN, APPOINT), post("{}", false).getActions(false));
        assertEquals(List.of(REMOVE, LOCK, PIN, PIN_ON_INSTANCE, BAN, BAN_FROM_INSTANCE, APPOINT, PURGE), post("{}", false).getActions(true));
        assertEquals(List.of(REMOVE, BAN, APPOINT), comment("{}", false).getActions(false));
        // Nobody bans themselves, and only their own comments speak for the moderators.
        assertEquals(List.of(REMOVE, LOCK, PIN), post("{}", true).getActions(false));
        assertEquals(List.of(REMOVE, DISTINGUISH), comment("{}", true).getActions(false));
    }

    @Test
    public void whatIsDoneCanBeUndone() throws JSONException {
        ModeratedContent post = post("{\"creator_banned_from_community\":true,\"creator_is_moderator\":true}", false);
        assertEquals(java.util.Set.of(LOCK, BAN, APPOINT), post.getDone());
        assertEquals(new ModerationRequest("post/lock", Map.of("post_id", 1, "locked", false)), post.write(LOCK, NOTHING_MORE, NOW));
        assertEquals(new ModerationRequest("community/ban_user", Map.of("community_id", 8, "person_id", 41, "ban", false, "remove_data", false)),
                post.write(BAN, NOTHING_MORE, NOW));
        assertEquals(new ModerationRequest("community/mod", Map.of("community_id", 8, "person_id", 41, "added", false)),
                post.write(APPOINT, NOTHING_MORE, NOW));
        assertEquals(java.util.Set.of(LOCK, BAN_FROM_INSTANCE), post("{\"creator\":{\"banned\":true}}", false).getDone());
    }

    @Test
    public void writesWhatLemmyWants() throws JSONException {
        ModeratedContent post = post("{}", false);
        assertEquals(new ModerationRequest("post/remove", Map.of("post_id", 1, "removed", true, "reason", "Spam")),
                post.write(REMOVE, new Decision(" Spam "), NOW));
        assertEquals(new ModerationRequest("post/feature", Map.of("post_id", 1, "featured", true, "feature_type", "Community")),
                post.write(PIN, NOTHING_MORE, NOW));
        assertEquals(new ModerationRequest("post/feature", Map.of("post_id", 1, "featured", true, "feature_type", "Local")),
                post.write(PIN_ON_INSTANCE, NOTHING_MORE, NOW));
        assertEquals(new ModerationRequest("admin/purge/post", Map.of("post_id", 1)), post.write(PURGE, NOTHING_MORE, NOW));
        ModeratedContent comment = comment("{}", true);
        assertEquals(new ModerationRequest("comment/remove", Map.of("comment_id", 5, "removed", true)), comment.write(REMOVE, NOTHING_MORE, NOW));
        assertEquals(new ModerationRequest("comment/distinguish", Map.of("comment_id", 5, "distinguished", true)),
                comment.write(DISTINGUISH, NOTHING_MORE, NOW));
        assertEquals(new ModerationRequest("admin/purge/comment", Map.of("comment_id", 5, "reason", "Law")),
                comment.write(PURGE, new Decision("Law"), NOW));
    }

    @Test
    public void aBanCanEndAndTakeEverythingWithIt() throws JSONException {
        Map<String, Object> ban = post("{}", false).write(BAN, new Decision("Spam", 3, true), NOW).getForm();
        assertEquals(1_000_000_000L + 3 * 86_400L, ban.get("expires"));
        assertEquals(true, ban.get("remove_data"));
        assertEquals("Spam", ban.get("reason"));
        assertEquals(new ModerationRequest("user/ban", Map.of("person_id", 41, "ban", true, "remove_data", false)),
                post("{}", false).write(BAN_FROM_INSTANCE, NOTHING_MORE, NOW));
        // Lemmy would also remove everything of somebody who is no longer banned.
        Map<String, Object> unban = PersonRequests.ban(41, false, new Decision("", 3, true), NOW).getForm();
        assertEquals(Map.of("person_id", 41, "ban", false, "remove_data", false), unban);
    }

    @Test
    public void aCommentShowsWhatWasDone() throws JSONException {
        Comment comment = Comment.read(view("{}").put("comment", new JSONObject().put("id", 5).put("path", "0.5").put("content", "Reply")
                .put("published", "2026-01-01T00:00:00Z").put("ap_id", "https://a.test/comment/5")));
        assertTrue(comment.moderated(REMOVE, true, false).isRemoved());
        assertFalse(comment.moderated(REMOVE, true, false).moderated(REMOVE, false, false).isRemoved());
        assertTrue(comment.moderated(BAN, true, false).isAuthorBanned());
        assertFalse(comment.moderated(BAN, true, false).isRemoved());
        assertTrue(comment.moderated(BAN, true, true).isRemoved());
        assertTrue(comment.moderated(APPOINT, true, false).isByModerator());
    }
}
