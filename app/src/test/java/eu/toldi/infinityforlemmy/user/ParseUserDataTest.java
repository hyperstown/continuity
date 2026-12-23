package eu.toldi.infinityforlemmy.user;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ParseUserDataTest {
    private static String user(String person, String view) {
        return "{\"person_view\":{\"person\":{\"id\":7,\"name\":\"bob\",\"banned\":false,\"published\":\"2023-06-01T10:00:00Z\","
                + "\"actor_id\":\"https://other.test/u/bob\",\"local\":false,\"deleted\":false,\"bot_account\":true,\"instance_id\":4"
                + person + "},\"counts\":{\"person_id\":7,\"post_count\":12,\"comment_count\":34}" + view + "}}";
    }

    @Test
    public void readsAProfile() throws Exception {
        UserData user = ParseUserData.readUser(user(",\"display_name\":\"Bob\",\"bio\":\"**Hello**\",\"banner\":\"https://other.test/b.png\"",
                ",\"is_admin\":true"));
        assertEquals("bob@other.test", user.getFullName());
        assertEquals("Bob", user.getShownName());
        assertEquals("**Hello**", user.getBio());
        assertEquals("https://other.test/b.png", user.getBanner());
        assertEquals(12, user.getStats().getPostCount());
        assertEquals(34, user.getStats().getCommentCount());
        assertTrue(user.isAdmin());
        assertTrue(user.isBotAccount());
    }

    @Test
    public void aProfileMayBeAlmostEmpty() throws Exception {
        UserData user = ParseUserData.readUser(user(",\"display_name\":null,\"bio\":null", ""));
        assertEquals("bob", user.getShownName());
        assertEquals("", user.getBio());
        assertEquals("", user.getBanner());
        assertEquals("", user.getIconUrl());
        assertFalse(user.isAdmin());
    }
}
