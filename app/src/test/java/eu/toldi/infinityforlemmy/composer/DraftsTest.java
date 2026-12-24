package eu.toldi.infinityforlemmy.composer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import eu.toldi.infinityforlemmy.utils.FakePreferences;

public class DraftsTest {
    private static final long DAY = 24 * 60 * 60 * 1000;

    private final SharedPreferences preferences = new FakePreferences();

    private Draft load(String key, long now) {
        return Drafts.INSTANCE.load(preferences, key, now);
    }

    private void save(String key, String content, long now) {
        Drafts.INSTANCE.save(preferences, key, new Draft(content, "bob@home.test"), now);
    }

    @Test
    public void draftsAreKeptFor30Days() {
        save("a", "Tea", 0);
        assertEquals(new Draft("Tea", "bob@home.test"), load("a", 30 * DAY));
        assertNull(load("a", 30 * DAY + 1));
        assertNull(load("b", 0));
        // The next one makes room.
        save("b", "Milk", 31 * DAY);
        assertEquals(1, preferences.getAll().size());
    }

    @Test
    public void emptyDraftsAreDeleted() {
        save("a", "Tea", 0);
        save("a", " \n", 1);
        assertTrue(preferences.getAll().isEmpty());
    }

    @Test
    public void draftsOfOlderVersionsHaveNoAuthor() {
        preferences.edit().putString("a", "{\"content\":\"Tea\",\"time\":5}").apply();
        assertEquals(new Draft("Tea", ""), load("a", 6));
        preferences.edit().putString("a", "not JSON").apply();
        assertNull(load("a", 6));
    }

    @Test
    public void keysTellAccountsAndInstancesApart() {
        assertEquals("bob@home.test|https://home.test|reply|comment:5", Drafts.key("bob@home.test", "https://home.test/", Drafts.REPLY, "comment:5"));
        assertEquals("||post|new", Drafts.key(null, null, Drafts.POST, "new"));
    }
}
