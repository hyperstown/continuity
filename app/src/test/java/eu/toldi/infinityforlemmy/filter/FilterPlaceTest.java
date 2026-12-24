package eu.toldi.infinityforlemmy.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import eu.toldi.infinityforlemmy.post.PostFeed;

public class FilterPlaceTest {
    private static final PostFeed NEWS = PostFeed.community("news@lemmy.world");
    private static final PostFeed HOME = PostFeed.home(PostFeed.LOCAL);

    @Test
    public void everywhereMeansAllLists() {
        assertTrue(FilterPlace.isFor(FilterPlace.EVERYWHERE, NEWS));
        assertTrue(FilterPlace.isFor(FilterPlace.EVERYWHERE, HOME));
        assertTrue(FilterPlace.isFor(FilterPlace.EVERYWHERE, PostFeed.search("tea", null, 0)));
        assertTrue(FilterPlace.isForCommunity(FilterPlace.EVERYWHERE, "news@lemmy.world"));
    }

    @Test
    public void aFilterWithoutPlacesAppliesNowhere() {
        assertFalse(FilterPlace.isFor("", NEWS));
        assertFalse(FilterPlace.isFor("", HOME));
    }

    @Test
    public void aPlaceCanBeOneOrAllOfItsKind() {
        assertTrue(FilterPlace.isFor("community:news@lemmy.world", NEWS));
        assertFalse(FilterPlace.isFor("community:news@other.test", NEWS));
        assertTrue(FilterPlace.isFor("community", NEWS));
        assertFalse(FilterPlace.isFor("community", HOME));
        assertTrue(FilterPlace.isFor("person:Bob@a.test\nhome", HOME));
        assertTrue(FilterPlace.isFor("person:Bob@a.test\nhome", PostFeed.person("bob@a.test", PostFeed.SUBMITTED)));
    }

    /** Older versions stored what the user typed, which was often the short name. */
    @Test
    public void aShortNameMeansAllCommunitiesWithThatName() {
        assertTrue(FilterPlace.isFor("community:News", NEWS));
        assertTrue(FilterPlace.isForCommunity("community:news", "news@other.test"));
        assertFalse(FilterPlace.isForCommunity("community:news", "worldnews@lemmy.world"));
    }

    /** In older versions, the id of a group was the list of its communities. */
    @Test
    public void groupsAreFoundByTheirIds() {
        String id = "news@lemmy.world,tea@a.test";
        String places = FilterPlace.write(Arrays.asList(new FilterPlace(FilterPlace.Kind.GROUP, id), new FilterPlace(FilterPlace.Kind.SEARCH, null)));
        assertTrue(FilterPlace.isFor(places, PostFeed.group(id)));
        assertFalse(FilterPlace.isFor(places, PostFeed.group("news@lemmy.world")));
        assertFalse(FilterPlace.isFor(places, NEWS));
        assertTrue(FilterPlace.isFor(places, PostFeed.search("tea", null, 0)));
    }

    @Test
    public void placesAreReadAsTheyWereWritten() {
        String places = "everywhere\ncommunity\ncommunity:news@lemmy.world\nperson:bob@a.test\ngroup:1,2\nhome\nsearch";
        assertEquals(places, FilterPlace.write(FilterPlace.read(places)));
        assertEquals("", FilterPlace.write(Collections.emptyList()));
        assertEquals(Collections.emptyList(), FilterPlace.read("\n unknown:x\n"));
    }
}
