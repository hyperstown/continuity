package eu.toldi.infinityforlemmy.post;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import eu.toldi.infinityforlemmy.SortType;
import eu.toldi.infinityforlemmy.utils.FakePreferences;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

public class PostFeedTest {
    private final FakePreferences sortTypes = new FakePreferences();
    private final FakePreferences settings = new FakePreferences();

    private SortType.Type sortType(PostFeed feed) {
        return feed.readSortType(sortTypes, settings, null).getType();
    }

    @Test
    public void everyFeedKeepsItsOwnOrder() {
        PostFeed subscribed = PostFeed.home(PostFeed.SUBSCRIBED);
        PostFeed all = PostFeed.home(PostFeed.ALL);
        PostFeed tea = PostFeed.community("tea@home.test");
        subscribed.saveSortType(sortTypes, new SortType(SortType.Type.NEW));
        all.saveSortType(sortTypes, new SortType(SortType.Type.TOP_WEEK));
        tea.saveSortType(sortTypes, new SortType(SortType.Type.OLD));
        assertEquals(SortType.Type.NEW, sortType(subscribed));
        assertEquals(SortType.Type.TOP_WEEK, sortType(all));
        assertEquals(SortType.Type.OLD, sortType(tea));
        assertEquals(SortType.Type.ACTIVE, sortType(PostFeed.home(PostFeed.LOCAL)));
        assertEquals(SortType.Type.HOT, sortType(PostFeed.community("cats@home.test")));
        assertEquals(SortType.Type.NEW, sortType(PostFeed.person("alice@home.test", PostFeed.SUBMITTED)));
    }

    @Test
    public void defaultsComeFromTheSettings() {
        settings.putString(SharedPreferencesUtils.SUBREDDIT_DEFAULT_SORT_TYPE, "Top").putString(SharedPreferencesUtils.SUBREDDIT_DEFAULT_SORT_TIME, "Month")
                .putString(SharedPreferencesUtils.USER_DEFAULT_SORT_TYPE, "Hot");
        assertEquals(SortType.Type.TOP_MONTH, sortType(PostFeed.community("tea@home.test")));
        assertEquals(SortType.Type.HOT, sortType(PostFeed.person("alice@home.test", PostFeed.SUBMITTED)));
    }

    @Test
    public void theAccountHasChosenAnOrderOnItsInstance() {
        PostFeed local = PostFeed.home(PostFeed.LOCAL);
        PostFeed tea = PostFeed.community("tea@home.test");
        assertEquals(SortType.Type.SCALED, local.readSortType(sortTypes, settings, "Scaled").getType());
        assertEquals("The app has an order for communities", SortType.Type.HOT, tea.readSortType(sortTypes, settings, "Scaled").getType());
        PostFeed.saveDefaultSort(PostFeed.Kind.COMMUNITY, settings, null);
        assertEquals(SortType.Type.SCALED, tea.readSortType(sortTypes, settings, "Scaled").getType());
        assertEquals("Lemmy's own default", SortType.Type.ACTIVE, tea.readSortType(sortTypes, settings, null).getType());
        PostFeed.saveDefaultSort(PostFeed.Kind.COMMUNITY, settings, SortType.Type.TOP_DAY);
        assertEquals(SortType.Type.TOP_DAY, tea.readSortType(sortTypes, settings, "Scaled").getType());
        local.saveSortType(sortTypes, new SortType(SortType.Type.OLD));
        assertEquals("What the user picked here counts", SortType.Type.OLD, local.readSortType(sortTypes, settings, "Scaled").getType());
    }

    /** Older versions had one order for all home feeds, and kept the period of "Top" elsewhere. */
    @Test
    public void ordersOfOlderVersionsAreUnderstood() {
        sortTypes.putString(SharedPreferencesUtils.SORT_TYPE_BEST_POST, "Scaled");
        assertEquals(SortType.Type.SCALED, sortType(PostFeed.home(PostFeed.SUBSCRIBED)));
        assertEquals(SortType.Type.SCALED, sortType(PostFeed.home(PostFeed.ALL)));
        sortTypes.putString(SharedPreferencesUtils.SORT_TYPE_BEST_POST, "Top");
        assertEquals("Lemmy needs a period", SortType.Type.TOP_ALL, sortType(PostFeed.home(PostFeed.SUBSCRIBED)));
        sortTypes.putString(SharedPreferencesUtils.SORT_TYPE_BEST_POST, "Rising");
        assertEquals(SortType.Type.ACTIVE, sortType(PostFeed.home(PostFeed.SUBSCRIBED)));
    }

    @Test
    public void readPostsAreOnlyLeftOutWhereTheUserWantsIt() {
        FakePreferences history = new FakePreferences();
        String me = "me@home.test";
        assertFalse(PostFeed.home(PostFeed.ALL).leavesOutReadPosts(history, me));
        history.putBoolean(me + SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_BASE, true);
        assertTrue(PostFeed.home(PostFeed.ALL).leavesOutReadPosts(history, me));
        assertTrue(PostFeed.group("tea").leavesOutReadPosts(history, me));
        assertFalse(PostFeed.community("tea@home.test").leavesOutReadPosts(history, me));
        assertFalse(PostFeed.person(me, PostFeed.SUBMITTED).leavesOutReadPosts(history, me));
        history.putBoolean(me + SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_IN_USERS_BASE, true);
        assertTrue(PostFeed.person(me, PostFeed.SAVED).leavesOutReadPosts(history, me));
        assertFalse(PostFeed.person(me, PostFeed.UPVOTED).leavesOutReadPosts(history, me));
        history.putBoolean(me + SharedPreferencesUtils.DONT_HIDE_SAVED_READ_POSTS, true);
        assertFalse(PostFeed.person(me, PostFeed.SAVED).leavesOutReadPosts(history, me));
    }
}
