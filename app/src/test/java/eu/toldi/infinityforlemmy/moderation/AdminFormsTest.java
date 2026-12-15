package eu.toldi.infinityforlemmy.moderation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Map;

public class AdminFormsTest {
    @Test
    public void temporaryBanExpiresAfterTheGivenDays() {
        Map<String, Object> ban = AdminForms.ban(41, true, " spam ", true, 3, 1_000_000_000_000L);
        assertEquals(41, ban.get("person_id"));
        assertEquals(true, ban.get("remove_data"));
        assertEquals("spam", ban.get("reason"));
        assertEquals(1_000_000_000L + 3 * 86_400L, ban.get("expires"));
    }

    @Test
    public void unbanningNeverRemovesContentOrExpires() {
        Map<String, Object> unban = AdminForms.ban(41, false, "", true, 3, 0);
        assertEquals(false, unban.get("remove_data"));
        assertFalse(unban.containsKey("expires"));
        assertFalse(unban.containsKey("reason"));
        assertEquals(Map.of("person_id", 41, "added", true), AdminForms.admin(41, true));
    }

    @Test
    public void bannedListUsesPersonIdsAndExpiry() throws Exception {
        ModerationPage page = ModerationPage.Companion.banned(new JSONObject("{\"banned\":["
                + "{\"person\":{\"id\":7,\"actor_id\":\"https://lemmy.test/u/troll\",\"ban_expires\":null}},"
                + "{\"person\":{\"id\":8,\"actor_id\":\"https://other.test/u/spam\",\"ban_expires\":\"2027-01-01T00:00:00Z\"}}]}"));
        assertEquals("troll@lemmy.test", page.getEntries().get(0).getTitle());
        assertEquals(Integer.valueOf(7), page.getEntries().get(0).getReport());
        assertEquals(0L, page.getEntries().get(0).getTimestamp());
        assertEquals(1798761600000L, page.getEntries().get(1).getTimestamp());
    }
}
