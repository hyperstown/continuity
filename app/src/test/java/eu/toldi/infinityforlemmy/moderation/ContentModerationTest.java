package eu.toldi.infinityforlemmy.moderation;

import org.json.JSONObject;
import org.junit.Test;
import java.util.Collections;
import java.util.Map;
import static org.junit.Assert.*;

public class ContentModerationTest {
    private final String canonical = "https://remote.test/post/610";
    private final ModeratorRoles mod = new ModeratorRoles(4, false, Collections.singleton(8));

    private JSONObject view(String kind) throws Exception {
        return new JSONObject().put(kind, new JSONObject().put("id", 1).put("ap_id", canonical)
                .put("name", "Title").put("content", "Reply").put("removed", false)
                .put("locked", true).put("featured_community", false))
                .put("community", new JSONObject().put("id", 8).put("name", "gardens"))
                .put("creator", new JSONObject().put("id", 41).put("name", "tester"))
                .put("creator_banned_from_community", false);
    }

    @Test public void contentActionsUseServerStateAndLocalIds() throws Exception {
        ModeratedContent post = new ModeratedContent(new ContentRef("post", 1, canonical), view("post"), mod);
        assertEquals(Map.of("post_id", 1, "locked", false), post.form(ContentAction.LOCK, ""));
        assertEquals(Map.of("post_id", 1, "featured", true, "feature_type", "Community"), post.form(ContentAction.FEATURE, ""));
        assertEquals(Map.of("community_id", 8, "person_id", 41, "ban", true,
                "remove_data", false, "reason", "spam"), post.form(ContentAction.BAN, " spam "));
        ModeratedContent comment = new ModeratedContent(new ContentRef("comment", 1, canonical), view("comment"), mod);
        assertFalse(comment.getActions().contains(ContentAction.LOCK));
        assertEquals(Map.of("comment_id", 1, "removed", true), comment.form(ContentAction.REMOVE, ""));
    }

    @Test public void mismatchedObjectAndUnmoderatedCommunityAreRejected() throws Exception {
        JSONObject view = view("post");
        ContentRef ref = new ContentRef("post", 1, canonical);
        assertThrows(IllegalArgumentException.class,
                () -> new ModeratedContent(new ContentRef("post", 1, canonical + "2"), view, mod));
        assertThrows(IllegalArgumentException.class, () -> new ModeratedContent(ref, view,
                new ModeratorRoles(4, false, Collections.singleton(5))));
        assertFalse(new ModeratedContent(ref, view, new ModeratorRoles(41, true, Collections.emptySet()))
                .getActions().contains(ContentAction.BAN));
    }

    @Test public void adminsCanPinOnTheInstanceBanSiteWideAndPurge() throws Exception {
        ModeratorRoles admin = new ModeratorRoles(4, true, Collections.emptySet());
        JSONObject view = view("post");
        view.getJSONObject("post").put("featured_local", true);
        ModeratedContent post = new ModeratedContent(new ContentRef("post", 1, canonical), view, admin);
        assertTrue(post.getActions().containsAll(java.util.List.of(ContentAction.FEATURE_LOCAL,
                ContentAction.BAN_SITE, ContentAction.PURGE)));
        assertEquals(Map.of("post_id", 1, "featured", false, "feature_type", "Local"),
                post.form(ContentAction.FEATURE_LOCAL, ""));
        assertEquals("user", post.route(ContentAction.BAN_SITE));
        assertEquals(Map.of("person_id", 41, "ban", true, "remove_data", false, "reason", "spam"),
                post.form(ContentAction.BAN_SITE, "spam"));
        assertEquals(Map.of("post_id", 1, "reason", "illegal"), post.form(ContentAction.PURGE, "illegal"));
        assertFalse(new ModeratedContent(new ContentRef("post", 1, canonical), view("post"), mod)
                .getActions().contains(ContentAction.PURGE));
    }

    @Test public void moderatorsDistinguishOnlyTheirOwnComments() throws Exception {
        ModeratorRoles author = new ModeratorRoles(41, false, Collections.singleton(8));
        ModeratedContent own = new ModeratedContent(new ContentRef("comment", 1, canonical), view("comment"), author);
        assertTrue(own.getActions().contains(ContentAction.DISTINGUISH));
        assertEquals(Map.of("comment_id", 1, "distinguished", true), own.form(ContentAction.DISTINGUISH, "ignored"));
        assertFalse(new ModeratedContent(new ContentRef("comment", 1, canonical), view("comment"), mod)
                .getActions().contains(ContentAction.DISTINGUISH));
    }
}
