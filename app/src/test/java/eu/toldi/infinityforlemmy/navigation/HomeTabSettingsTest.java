package eu.toldi.infinityforlemmy.navigation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import eu.toldi.infinityforlemmy.navigation.HomeTabKind;
import eu.toldi.infinityforlemmy.navigation.HomeTabSettings;
import eu.toldi.infinityforlemmy.post.PostFeed;
import eu.toldi.infinityforlemmy.utils.FakePreferences;

public class HomeTabSettingsTest {
    private final FakePreferences preferences = new FakePreferences();
    private final HomeTabSettings settings = new HomeTabSettings(preferences, "me@home.test");

    @Test
    public void theFirstTabsAreTheFeedsOfTheInstance() {
        assertEquals(3, settings.getCount());
        assertEquals(PostFeed.home(PostFeed.SUBSCRIBED), settings.getChosen().get(0).getFeed());
        assertEquals(PostFeed.home(PostFeed.LOCAL), settings.getChosen().get(1).getFeed());
        assertEquals(PostFeed.home(PostFeed.ALL), settings.getChosen().get(2).getFeed());
    }

    /** The numbers are those that Eternity stored. */
    @Test
    public void olderSettingsKeepTheirMeaning() {
        String tab = "me@home.test_main_page_tab_1_";
        preferences.putInt(tab + "post_type", 3).putString(tab + "name", "tea@other.test").putInt("me@home.test_main_page_tab_count", 1);
        assertEquals(1, settings.getCount());
        assertEquals(PostFeed.community("tea@other.test"), settings.getChosen().get(0).getFeed());
        preferences.putInt(tab + "post_type", 9);
        assertEquals(PostFeed.person("me@home.test", PostFeed.SAVED), settings.getChosen().get(0).getFeed());
        preferences.putInt(tab + "post_type", 10);
        assertEquals("Gilded posts are gone", HomeTabKind.SUBSCRIBED, settings.getChosen().get(0).getKind());
    }

    @Test
    public void anotherKindForgetsTheName() {
        HomeTabSettings.ChosenTab tab = settings.getChosen().get(1);
        tab.setKind(HomeTabKind.COMMUNITY);
        assertNull("The user has to choose one first", tab.getFeed());
        tab.setName("tea@other.test");
        tab.setKind(HomeTabKind.COMMUNITY);
        assertEquals(PostFeed.community("tea@other.test"), tab.getFeed());
        tab.setKind(HomeTabKind.PERSON);
        assertEquals("", tab.getName());
        assertNull(tab.getFeed());
    }

    @Test
    public void everyKindIsStored() {
        for (HomeTabKind kind : settings.getKinds()) {
            settings.getChosen().get(2).setKind(kind);
            assertEquals(kind, settings.getChosen().get(2).getKind());
        }
    }

    @Test
    public void withoutAnAccountThereAreFewerKinds() {
        HomeTabSettings signedOut = new HomeTabSettings(preferences, null);
        assertFalse(signedOut.getKinds().contains(HomeTabKind.SAVED));
        assertTrue(signedOut.getKinds().contains(HomeTabKind.COMMUNITY));
        preferences.putInt("_main_page_tab_1_post_type", 9);
        assertEquals(HomeTabKind.SUBSCRIBED, signedOut.getChosen().get(0).getKind());
        signedOut.setCount(2);
        assertEquals("Every account has its own tabs", 3, settings.getCount());
    }
}
