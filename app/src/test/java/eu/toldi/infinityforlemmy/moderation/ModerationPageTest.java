package eu.toldi.infinityforlemmy.moderation;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ModerationPageTest {
    @Test public void commentReportsKeepTheReportAndContentIdsSeparate() throws Exception {
        var row = new JSONObject("{\"comment_report\":{\"id\":90,\"original_comment_text\":\"before edit\","
                + "\"reason\":\"spam\",\"published\":\"2026-01-01T00:00:00Z\",\"resolved\":false},"
                + "\"comment\":{\"id\":71},\"post\":{\"id\":32},\"creator\":{\"name\":\"reporter\"}}");
        var json = new JSONObject().put("comment_reports", new org.json.JSONArray().put(row));
        var page = ModerationPage.Companion.reports(json, "comment");
        var entry = page.getEntries().get(0);
        assertEquals(Integer.valueOf(90), entry.getReport());
        assertEquals(Integer.valueOf(71), entry.getComment());
        assertEquals(Integer.valueOf(32), entry.getPost());
        assertEquals("before edit", entry.getTitle());
        assertFalse(page.getHasMore());
    }

    @Test public void logInterleavesCategoriesWithAnonymousModeratorsAndReversedActions() throws Exception {
        var json = new JSONObject("{\"removed_posts\":[{\"mod_remove_post\":{\"id\":3,\"removed\":false,"
                + "\"when_\":\"2026-01-03T00:00:00Z\"},\"post\":{\"id\":7,\"name\":\"Restored post\"}}],"
                + "\"locked_posts\":[{\"mod_lock_post\":{\"id\":1,\"locked\":true,\"when_\":\"2026-01-01T00:00:00Z\"}}]}");
        var entries = ModerationPage.Companion.log(json).getEntries();
        assertEquals(2, entries.size());
        assertEquals("Restored", entries.get(0).getTitle());
        assertEquals(Integer.valueOf(7), entries.get(0).getPost());
        assertEquals("Locked post", entries.get(1).getTitle());
    }
}
