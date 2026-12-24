package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FilterListTest {

    @Test
    public void aNameWithoutAnInstanceMeansAllOfThem() {
        assertTrue(FilterList.hasName("cats, News", "news@lemmy.world"));
        assertTrue(FilterList.hasName("/c/news", "news@other.test"));
        assertFalse(FilterList.hasName("news", "worldnews@lemmy.world"));
    }

    @Test
    public void aFullNameMeansOnlyThatOne() {
        assertTrue(FilterList.hasName("!news@lemmy.world", "news@lemmy.world"));
        assertTrue(FilterList.hasName("@Alice@a.test", "alice@a.test"));
        assertFalse(FilterList.hasName("news@lemmy.world", "news@other.test"));
    }

    @Test
    public void wordsAreFoundInAnyCase() {
        assertTrue(FilterList.hasWordOf("tea , Coffee", "Good COFFEE"));
        assertFalse(FilterList.hasWordOf(" , ,", "Good coffee"));
        assertTrue(FilterList.isEmpty(" , "));
        assertTrue(FilterList.isEmpty(null));
    }

    @Test
    public void websitesAreNotMistakenForParts() {
        assertTrue(FilterList.hasWebsiteOf("example.com", "https://old.example.com/page"));
        assertTrue(FilterList.hasWebsiteOf("https://example.com/", "https://example.com/page"));
        assertTrue(FilterList.hasWebsiteOf("youtube", "https://m.youtube.com/watch?v=1"));
        assertFalse(FilterList.hasWebsiteOf("t.co", "https://reddit.com/r/all"));
        assertFalse(FilterList.hasWebsiteOf("example.com", "https://other.test/?from=example.com"));
        assertFalse(FilterList.hasWebsiteOf("example.com", ""));
    }
}
