package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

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
    public void anInstanceCanStandForAllNamesOnIt() {
        assertTrue(FilterList.hasName("tea, *@a.test", "alice@a.test"));
        assertTrue(FilterList.hasName("!*@A.test", "news@a.test"));
        assertFalse(FilterList.hasName("*@a.test", "alice@b.a.test"));
    }

    @Test
    public void addingLeavesOutWhatIsThere() {
        assertEquals("tea", FilterList.add(null, "tea"));
        assertEquals("tea", FilterList.add(" , ", "tea"));
        assertEquals("tea, Coffee,milk", FilterList.add("tea, Coffee", "coffee,milk,TEA"));
        assertEquals("tea", FilterList.add("tea", null));
        assertEquals(Arrays.asList("tea", "Coffee"), FilterList.split("tea,, Coffee ,"));
        assertTrue(FilterList.has("tea, Coffee", "coffee"));
        assertFalse(FilterList.has("tea, Coffee", "cof"));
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
