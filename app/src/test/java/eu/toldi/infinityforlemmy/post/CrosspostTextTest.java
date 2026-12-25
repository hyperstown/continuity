package eu.toldi.infinityforlemmy.post;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CrosspostTextTest {
    @Test
    public void theFirstLineNamesTheOriginal() {
        assertEquals("https://a.test/post/12", CrosspostText.findOriginal("cross-posted from: https://a.test/post/12"));
        assertEquals("https://a.test/post/12", CrosspostText.findOriginal("Cross-posted from: https://a.test/post/12/\n\nMy own words"));
        assertEquals("https://a.test/post/12", CrosspostText.findOriginal("\ncross-posted from: https://a.test/post/12 \n\n> Tea\n> \n\n> is hot\n"));
    }

    @Test
    public void theWebsiteWritesItInManyLanguages() {
        assertEquals("https://a.test/post/12", CrosspostText.findOriginal("Quergepostet von: https://a.test/post/12\n\n> Tee"));
        assertEquals("https://a.test/post/12", CrosspostText.findOriginal("\u0437 https://a.test/post/12\n\n> \u0427\u0430\u0439"));
    }

    @Test
    public void otherLinksMeanNothing() {
        assertNull(CrosspostText.findOriginal(null));
        assertNull(CrosspostText.findOriginal(""));
        assertNull(CrosspostText.findOriginal("See https://a.test/post/12\n\nIt is good"));
        assertNull(CrosspostText.findOriginal("cross-posted from: https://a.test/comment/12"));
        assertNull(CrosspostText.findOriginal("cross-posted from: https://a.test/post/12 and https://a.test/post/13"));
        assertNull(CrosspostText.findOriginal("Look\ncross-posted from: https://a.test/post/12"));
    }
}
