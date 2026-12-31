package eu.toldi.infinityforlemmy.user;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import eu.toldi.infinityforlemmy.utils.FakePreferences;
import kotlin.Pair;

public class NameSettingsTest {
    private final FakePreferences settings = new FakePreferences();
    private final FakePreferences screen = new FakePreferences();

    private NameSettings read(NamePlace place) {
        return NameSettings.read(settings, "me@home.test", place, place == NamePlace.POST ? screen : settings);
    }

    /** As it is shown: the name, and "@" with the instance unless that is hidden. */
    private static String write(NameSettings names, NameKind kind, String displayName, String fullName) {
        NameSettings.Written written = names.write(kind, displayName, fullName);
        return written.getInstance() == null ? written.getName() : written.getName() + "@" + written.getInstance();
    }

    private String community(String instance) {
        return write(read(NamePlace.LIST), NameKind.COMMUNITY, "Cats and more", "cats@" + instance);
    }

    private String person(String instance) {
        return write(read(NamePlace.LIST), NameKind.PERSON, "Jane Doe", "jane@" + instance);
    }

    @Test
    public void namesAreDisplayNamesWithTheirInstance() {
        assertEquals("Cats and more@home.test", community("home.test"));
        assertEquals("Jane Doe@other.test", person("other.test"));
        assertFalse(read(NamePlace.LIST).getColorsInstances());
    }

    @Test
    public void communitiesAndPeopleHaveTheirOwnStyle() {
        NameKind.COMMUNITY.choose(settings, NameStyle.PREFIXED_NAME);
        assertEquals("c/cats@other.test", community("other.test"));
        assertEquals("Jane Doe@other.test", person("other.test"));
        NameKind.PERSON.choose(settings, NameStyle.PREFIXED_NAME);
        assertEquals("u/jane@other.test", person("other.test"));
        NameKind.PERSON.choose(settings, NameStyle.NAME);
        assertEquals("jane@other.test", person("other.test"));
    }

    @Test
    public void theOwnInstanceCanBeLeftOut() {
        NameKind.COMMUNITY.choose(settings, NamedInstances.OTHERS);
        assertEquals("Cats and more", community("home.test"));
        assertEquals("Cats and more", community("Home.Test"));
        assertEquals("Cats and more@other.test", community("other.test"));
        assertEquals("Jane Doe@home.test", person("home.test"));
        NameKind.PERSON.choose(settings, NamedInstances.NONE);
        assertEquals("Jane Doe", person("other.test"));
    }

    @Test
    public void withoutAnAccountTheOwnInstanceIsTheChosenOne() {
        NameKind.COMMUNITY.choose(settings, NamedInstances.OTHERS);
        settings.putString("anonymous_account_instance", "https://other.test/");
        NameSettings names = NameSettings.read(settings, null, NamePlace.LIST);
        assertEquals("Cats", write(names, NameKind.COMMUNITY, "Cats", "cats@other.test"));
        assertEquals("Cats@home.test", write(names, NameKind.COMMUNITY, "Cats", "cats@home.test"));
    }

    @Test
    public void whoHasNoDisplayNameGoesByTheirName() {
        NameSettings names = read(NamePlace.LIST);
        assertEquals("jane@other.test", write(names, NameKind.PERSON, "", "jane@other.test"));
        assertEquals("jane@other.test", write(names, NameKind.PERSON, null, "jane@other.test"));
        assertNull("There is none to show", names.write(NameKind.PERSON, "Jane", "jane").getInstance());
    }

    /** The switches that each place had are what counts for those who have not chosen anything since. */
    @Test
    public void olderSettingsKeepTheirMeaning() {
        settings.putBoolean("hide_subreddit_and_user_prefix", true);
        screen.putBoolean("post_detail_display_name_instead_of_user_name", false);
        settings.putBoolean("comment_hide_user_instance", false).putBoolean("comment_display_name_instead_of_user_name", false);
        assertEquals("Jane Doe", write(read(NamePlace.LIST), NameKind.PERSON, "Jane Doe", "jane@other.test"));
        assertEquals("jane@other.test", write(read(NamePlace.POST), NameKind.PERSON, "Jane Doe", "jane@other.test"));
        assertEquals("jane@other.test", write(read(NamePlace.COMMENT), NameKind.PERSON, "Jane Doe", "jane@other.test"));

        NameKind.PERSON.choose(settings, NameStyle.PREFIXED_NAME);
        NameKind.PERSON.choose(settings, NamedInstances.OTHERS);
        for (NamePlace place : NamePlace.values()) {
            assertEquals("u/jane@other.test", write(read(place), NameKind.PERSON, "Jane Doe", "jane@other.test"));
        }
        assertEquals("Cats", write(read(NamePlace.LIST), NameKind.COMMUNITY, "Cats", "cats@other.test"));
    }

    @Test
    public void communitiesAreInTheOrderOfWhatIsShown() {
        List<SubscribedSubredditData> communities = List.of(
                new SubscribedSubredditData(1, "Art", "zebras@home.test", "", "me@home.test", false),
                new SubscribedSubredditData(2, "boats", "Boats@home.test", "", "me@home.test", false),
                new SubscribedSubredditData(3, "Zoo", "animals@home.test", "", "me@home.test", false));
        assertEquals(List.of("Art", "boats", "Zoo"), list(communities));
        NameKind.COMMUNITY.choose(settings, NameStyle.PREFIXED_NAME);
        assertEquals(List.of("c/animals", "c/Boats", "c/zebras"), list(communities));
    }

    private List<String> list(List<SubscribedSubredditData> communities) {
        List<String> names = new ArrayList<>();
        for (Pair<String, SubscribedSubredditData> community : read(NamePlace.LIST).list(communities)) {
            names.add(community.getFirst());
        }
        return names;
    }
}
