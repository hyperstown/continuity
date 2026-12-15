package eu.toldi.infinityforlemmy.activities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class BrowsedCommunityTest {
    @Test
    public void readsACommunityViewFromListCommunities() throws Exception {
        BrowsedCommunity pending = BrowsedCommunity.parse(new JSONObject("{\"community\":{\"id\":3,\"title\":\"Linux\","
                + "\"actor_id\":\"https://other.test/c/linux\",\"icon\":null,\"nsfw\":false},"
                + "\"counts\":{\"subscribers\":1200,\"users_active_month\":80},\"subscribed\":\"Pending\"}"));
        assertEquals("linux@other.test", pending.getQualifiedName());
        assertEquals("", pending.getIcon());
        assertEquals(1200, pending.getSubscribers());
        assertEquals(80, pending.getActiveMonthly());
        assertTrue(pending.getSubscribed());

        BrowsedCommunity guest = BrowsedCommunity.parse(new JSONObject("{\"community\":{\"id\":4,\"title\":\"Cats\","
                + "\"actor_id\":\"https://lemmy.test/c/cats\",\"icon\":\"https://lemmy.test/i.png\"}}"));
        assertFalse(guest.getSubscribed());
        assertEquals(0, guest.getSubscribers());
    }
}
