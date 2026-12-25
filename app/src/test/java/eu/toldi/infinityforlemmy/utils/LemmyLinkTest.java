package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import okhttp3.HttpUrl;

public class LemmyLinkTest {
    private static final String HOME = "https://home.test/";

    private static LemmyLink read(String link) {
        HttpUrl url = LemmyLink.readAddress(link, HOME);
        return url == null ? null : LemmyLink.read(url);
    }

    private static void assertName(LemmyLink.Kind kind, String fullName, String link) {
        LemmyLink read = read(link);
        assertEquals(link, kind, read.kind);
        assertEquals(link, fullName, read.fullName);
    }

    private static void assertId(LemmyLink.Kind kind, int id, String address, String link) {
        LemmyLink read = read(link);
        assertEquals(link, kind, read.kind);
        assertEquals(link, id, read.id);
        assertEquals(link, address, read.address);
    }

    @Test
    public void readsCommunitiesAndPeople() {
        assertName(LemmyLink.Kind.COMMUNITY, "tea@other.test", "https://other.test/c/tea");
        assertName(LemmyLink.Kind.COMMUNITY, "tea@other.test", "https://other.test/c/tea/?sort=New#top");
        assertName(LemmyLink.Kind.COMMUNITY, "tea@third.test", "https://other.test/c/tea@third.test");
        assertName(LemmyLink.Kind.COMMUNITY, "tea@mbin.test", "https://mbin.test/m/tea");
        assertName(LemmyLink.Kind.COMMUNITY, "tea@127.0.0.1:19131", "http://127.0.0.1:19131/c/tea");
        assertName(LemmyLink.Kind.PERSON, "ann.b-c@other.test", "https://other.test/u/ann.b-c");
        assertName(LemmyLink.Kind.PERSON, "ann@masto.test", "https://masto.test/users/ann");
        assertName(LemmyLink.Kind.PERSON, "ann@masto.test", "https://mbin.test/u/@ann@masto.test");
        assertName(LemmyLink.Kind.COMMUNITY, "\u0447\u0430\u0439@other.test", "https://other.test/c/%D1%87%D0%B0%D0%B9");
        assertName(LemmyLink.Kind.PERSON, "ann@third.test", "https://other.test/u/ann%40third.test");
    }

    @Test
    public void linksWithoutAHostBelongToTheOwnInstance() {
        assertName(LemmyLink.Kind.COMMUNITY, "tea@home.test", "/c/tea");
        assertName(LemmyLink.Kind.COMMUNITY, "tea@other.test", "/c/tea@other.test");
        assertName(LemmyLink.Kind.PERSON, "ann@other.test", "/u/ann@other.test");
        assertId(LemmyLink.Kind.POST, 12, "https://home.test/post/12", "/post/12");
    }

    @Test
    public void knowsWhetherTheHostWasWrittenDown() {
        assertTrue(read("/c/tea@other.test").isHostNamed);
        // Many websites have such addresses.
        assertFalse(read("https://video.test/c/tea").isHostNamed);
    }

    @Test
    public void readsPosts() {
        assertId(LemmyLink.Kind.POST, 12, "https://other.test/post/12", "https://other.test/post/12?scrollToComments=true");
        assertId(LemmyLink.Kind.POST, 12, "https://other.test/post/12/a-title", "https://other.test/post/12/a-title");
        assertId(LemmyLink.Kind.POST, 12, "https://piefed.test/c/tea/p/12/a-title", "https://piefed.test/c/tea/p/12/a-title");
        assertId(LemmyLink.Kind.POST, 12, "https://mbin.test/m/tea/t/12/A-title", "https://mbin.test/m/tea/t/12/A-title");
    }

    @Test
    public void readsComments() {
        assertId(LemmyLink.Kind.COMMENT, 34, "https://other.test/comment/34", "https://other.test/comment/34");
        assertId(LemmyLink.Kind.COMMENT, 34, "https://other.test/comment/34", "https://other.test/post/12/34");
        assertId(LemmyLink.Kind.COMMENT, 34, "https://piefed.test/comment/34", "https://piefed.test/post/12#comment_34");
        assertId(LemmyLink.Kind.COMMENT, 34, "https://piefed.test/comment/34", "https://piefed.test/c/tea/p/12/a-title#comment_34");
        assertId(LemmyLink.Kind.COMMENT, 34, "https://mbin.test/m/tea/t/12/-/comment/34", "https://mbin.test/m/tea/t/12/-/comment/34");
        assertId(LemmyLink.Kind.COMMENT, 34, "http://127.0.0.1:19131/comment/34", "http://127.0.0.1:19131/post/12/34");
    }

    @Test
    public void followsTheSitesThatSendVisitorsOn() {
        for (String service : new String[]{"vger.to", "go.getvoyager.app", "lemmyverse.link", "threadiverse.link", "lemsha.re"}) {
            assertId(LemmyLink.Kind.POST, 12, "https://other.test/post/12", "https://" + service + "/other.test/post/12");
            assertName(LemmyLink.Kind.COMMUNITY, "tea@other.test", "https://" + service + "/other.test/c/tea");
        }
        assertId(LemmyLink.Kind.POST, 12, "https://other.test/post/12", "https://lemsha.re/https://other.test/post/12");
        assertId(LemmyLink.Kind.POST, 12, "https://other.test/post/12", "vger://other.test/post/12");
        assertEquals("https://vger.to/", LemmyLink.readAddress("https://vger.to/", HOME).toString());
        assertEquals("https://lemmyverse.link/about", LemmyLink.readAddress("https://lemmyverse.link/about", HOME).toString());
    }

    @Test
    public void leavesOtherPagesAlone() {
        assertNull(read("https://other.test/"));
        assertNull(read("https://other.test/modlog"));
        assertNull(read("https://other.test/pictrs/image/a.png"));
        assertNull(read("https://other.test/c/tea/about"));
        assertNull(read("https://other.test/post/new"));
        assertNull(read("https://other.test/post/99999999999999"));
        assertNull(LemmyLink.readAddress("mailto:ann@other.test", HOME));
        assertNull(LemmyLink.readAddress("matrix:u/ann:other.test", HOME));
    }
}
