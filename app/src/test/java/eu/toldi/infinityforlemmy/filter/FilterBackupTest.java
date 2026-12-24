package eu.toldi.infinityforlemmy.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

public class FilterBackupTest {
    private static final String OLD_POST_FILTERS = "[{\"name\":\"Quiet\",\"maxVote\":-1,\"minVote\":0,\"maxComments\":50,\"minComments\":-1,"
            + "\"maxAwards\":-1,\"minAwards\":-1,\"onlyNSFW\":true,\"onlySpoiler\":true,\"postTitleExcludesRegex\":\"^A\","
            + "\"postTitleContainsStrings\":\"tea\",\"excludeSubreddits\":\"news,cats@a.test\",\"excludeUsers\":\"bob\","
            + "\"excludeDomains\":\"example.com\",\"containTextType\":true,\"containLinkType\":false,\"containImageType\":true,"
            + "\"containGifType\":true,\"containVideoType\":false,\"containGalleryType\":true},{\"name\":\"Unused\",\"maxVote\":5}]";
    private static final String OLD_PLACES = "[{\"name\":\"Quiet\",\"usage\":1,\"nameOfUsage\":\"--\"},"
            + "{\"name\":\"Quiet\",\"usage\":2,\"nameOfUsage\":\"news\"},{\"name\":\"Quiet\",\"usage\":3,\"nameOfUsage\":\"--\"},"
            + "{\"name\":\"Quiet\",\"usage\":4,\"nameOfUsage\":\"Garden\"},{\"name\":\"Quiet\",\"usage\":5,\"nameOfUsage\":\"--\"}]";

    @Test
    public void readsPostFiltersOfOlderVersions() {
        List<PostFilter> filters = FilterBackup.read(OLD_POST_FILTERS, OLD_PLACES, PostFilter.class);
        assertEquals(2, filters.size());
        PostFilter filter = filters.get(0);
        assertEquals("Quiet", filter.name);
        assertEquals("home\ncommunity:news\nperson\ngroup:Garden\nsearch", filter.places);
        assertEquals(Integer.valueOf(0), filter.minScore);
        assertNull(filter.maxScore);
        assertNull(filter.minComments);
        assertEquals(Integer.valueOf(50), filter.maxComments);
        assertTrue(filter.onlyNsfw);
        assertEquals("^A", filter.excludedPattern);
        assertEquals("", filter.requiredPattern);
        assertEquals("", filter.excludedWords);
        assertEquals("tea", filter.requiredWords);
        assertEquals("news,cats@a.test", filter.excludedCommunities);
        assertEquals("bob", filter.excludedPeople);
        assertEquals("example.com", filter.excludedWebsites);
        assertTrue(filter.excludes(PostFilter.Type.LINK) && filter.excludes(PostFilter.Type.VIDEO));
        assertFalse(filter.excludes(PostFilter.Type.TEXT) || filter.excludes(PostFilter.Type.GALLERY));

        // Such a filter applied nowhere.
        assertEquals("", filters.get(1).places);
        assertEquals(Integer.valueOf(5), filters.get(1).maxScore);
    }

    @Test
    public void readsCommentFiltersOfOlderVersions() {
        List<CommentFilter> filters = FilterBackup.read("[{\"name\":\"All\",\"maxVote\":-1,\"minVote\":-1,\"excludeStrings\":\"spam\"},"
                + "{\"name\":\"One\",\"excludeUsers\":\"bob@a.test\"}]", "[{\"name\":\"One\",\"usage\":1,\"nameOfUsage\":\"tea\"}]", CommentFilter.class);
        assertEquals("spam", filters.get(0).excludedWords);
        assertNull(filters.get(0).minScore);
        // Without places, it applied to all comments.
        assertEquals(FilterPlace.EVERYWHERE, filters.get(0).places);
        assertEquals("bob@a.test", filters.get(1).excludedPeople);
        assertEquals("community:tea", filters.get(1).places);
    }

    @Test
    public void readsWhatThisVersionWrites() {
        PostFilter filter = new PostFilter();
        filter.name = "New";
        filter.places = "group:a,b\nhome";
        filter.minScore = -1;
        filter.excludedWords = "tea";
        filter.exclude(PostFilter.Type.IMAGE);
        String backup = new Gson().toJson(Collections.singletonList(filter));
        assertTrue(filter.isSame(FilterBackup.read(backup, null, PostFilter.class).get(0)));
    }
}
