package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LemmyUtilsTest {
    @Test
    public void fullNamesHaveANameAndAHost() {
        assertArrayEquals(new String[]{"android", "lemmy.world"}, LemmyUtils.splitFullName("android@lemmy.world"));
        assertArrayEquals(new String[]{"sample", "127.0.0.1:19131"}, LemmyUtils.splitFullName("sample@127.0.0.1:19131"));
        assertArrayEquals(new String[]{"android", ""}, LemmyUtils.splitFullName("android"));
    }

    @Test
    public void aFullNameIsMadeOfTheNameAndTheHostOfTheAddress() {
        assertEquals("android@lemmy.world", LemmyUtils.fullName("android", "https://lemmy.world/c/android"));
        assertEquals("ann@127.0.0.1:19131", LemmyUtils.fullName("ann", "http://127.0.0.1:19131/u/ann"));
        // Other software uses addresses that do not contain the name.
        assertEquals("ann@mastodon.test", LemmyUtils.fullName("ann", "https://mastodon.test/ap/users/115"));
        assertEquals("ann@lemmy.world", LemmyUtils.fullName("ann@lemmy.world", "https://other.test/u/ann"));
    }

    @Test
    public void theHostOfAnAddressKeepsItsPort() {
        assertEquals("lemmy.world", LemmyUtils.host("https://lemmy.world/"));
        assertEquals("lemmy.world", LemmyUtils.host("https://lemmy.world?x=1"));
        assertEquals("lemmy.world", LemmyUtils.host("lemmy.world"));
        assertEquals("localhost:8536", LemmyUtils.host("http://localhost:8536/post/1#comment"));
    }

    @Test
    public void anInstanceIsReadHoweverItWasTyped() {
        assertEquals("https://lemmy.world/", LemmyUtils.instanceUrl("lemmy.world"));
        assertEquals("https://lemmy.world/", LemmyUtils.instanceUrl("  https://Lemmy.World/  "));
        assertEquals("https://lemmy.world/", LemmyUtils.instanceUrl("https://lemmy.world/c/android?sort=New#top"));
        assertEquals("http://127.0.0.1:19131/", LemmyUtils.instanceUrl("http://127.0.0.1:19131"));
        assertEquals("https://localhost:8536/", LemmyUtils.instanceUrl("localhost:8536"));
    }

    @Test
    public void whatIsNoInstanceIsRejected() {
        assertNull(LemmyUtils.instanceUrl(""));
        assertNull(LemmyUtils.instanceUrl("https://"));
        assertNull(LemmyUtils.instanceUrl("lemmy world"));
        assertNull(LemmyUtils.instanceUrl("ftp://lemmy.world"));
        assertNull(LemmyUtils.instanceUrl("https://ann:secret@lemmy.world"));
        assertNull(LemmyUtils.instanceUrl("ann@lemmy.world"));
    }

    @Test
    public void timesAreReadWithAndWithoutAZone() {
        assertEquals(1685613600000L, (long) LemmyUtils.dateStringToMills("2023-06-01T10:00:00Z"));
        assertEquals(1685613600123L, (long) LemmyUtils.dateStringToMills("2023-06-01T10:00:00.123456Z"));
        assertEquals(1685613600000L, (long) LemmyUtils.dateStringToMills("2023-06-01T10:00:00"));
        assertEquals(0L, (long) LemmyUtils.dateStringToMills(null));
        assertEquals(0L, (long) LemmyUtils.dateStringToMills("yesterday"));
    }
}
