package eu.toldi.infinityforlemmy.navigation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static eu.toldi.infinityforlemmy.navigation.FeedAction.*;

import org.junit.Test;

import java.util.Arrays;

import eu.toldi.infinityforlemmy.utils.FakePreferences;

public class NavigationSettingsTest {
    private final FakePreferences preferences = new FakePreferences();

    @Test
    public void everyScreenHasDefaultsThatWorkThere() {
        assertEquals(Arrays.asList(SUBSCRIPTIONS, GROUPS, INBOX, PROFILE), new NavigationSettings(preferences, true, true).getBar());
        assertEquals(Arrays.asList(SUBSCRIPTIONS, GROUPS, REFRESH, SORT), new NavigationSettings(preferences, true, false).getBar());
        assertEquals(Arrays.asList(HOME, SUBSCRIPTIONS, INBOX, PROFILE), new NavigationSettings(preferences, false, true).getBar());
        assertEquals(Arrays.asList(HOME, SUBSCRIPTIONS, GROUPS, REFRESH), new NavigationSettings(preferences, false, false).getBar());
        assertEquals(SUBMIT, new NavigationSettings(preferences, true, true).getButton());
        assertEquals(FILTER, new NavigationSettings(preferences, true, false).getButton());
    }

    /** The numbers are those that Eternity stored. */
    @Test
    public void olderSettingsKeepTheirMeaning() {
        preferences.putInt("main_activity_bottom_app_bar_option_count", 2).putInt("main_activity_bottom_app_bar_option_1", 19)
                .putInt("main_activity_bottom_app_bar_option_2", 8).putInt("main_activity_bottom_app_bar_fab", 10)
                .putInt("other_activities_bottom_app_bar_option_1", 20).putInt("other_activities_bottom_app_bar_option_2", 4)
                .putInt("-main_activity_bottom_app_bar_option_1", 6);
        NavigationSettings mainPage = new NavigationSettings(preferences, true, true);
        assertEquals(Arrays.asList(TOP, SEARCH), mainPage.getBar());
        assertEquals(TOP, mainPage.getButton());
        assertEquals(Arrays.asList(TOP, GROUPS, INBOX, PROFILE), new NavigationSettings(preferences, false, true).getBar());
        assertEquals(Arrays.asList(SORT, GROUPS, REFRESH, SORT), new NavigationSettings(preferences, true, false).getBar());
    }

    @Test
    public void actionsThatDoNotExistHereFallBackToTheDefault() {
        // The list of gilded posts is gone, and the inbox needs an account.
        preferences.putInt("main_activity_bottom_app_bar_option_1", 18).putInt("main_activity_bottom_app_bar_option_2", 99)
                .putInt("-main_activity_bottom_app_bar_option_3", 2);
        assertEquals(Arrays.asList(SUBSCRIPTIONS, GROUPS, INBOX, PROFILE), new NavigationSettings(preferences, true, true).getBar());
        NavigationSettings signedOut = new NavigationSettings(preferences, true, false);
        assertEquals(REFRESH, signedOut.getBar().get(2));
        assertFalse(signedOut.getBarChoices().contains(INBOX));
        assertFalse(signedOut.getButtonChoices().contains(SUBMIT));
    }

    @Test
    public void whatTheUserChoosesIsStored() {
        NavigationSettings settings = new NavigationSettings(preferences, false, true);
        for (FeedAction action : settings.getBarChoices()) {
            settings.setBarAction(3, action);
            assertEquals(action, settings.getBar().get(3));
        }
        for (FeedAction action : settings.getButtonChoices()) {
            settings.setButton(action);
            assertEquals(action, settings.getButton());
        }
        settings.setBarSize(2);
        assertEquals(2, settings.getBar().size());
        assertTrue(new NavigationSettings(preferences, true, true).getBar().contains(PROFILE));
    }
}
