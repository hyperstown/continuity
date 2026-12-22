package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

public class LemmyUtilsTest {
    @Test
    public void fullNamesHaveANameAndAHost() {
        assertArrayEquals(new String[]{"android", "lemmy.world"}, LemmyUtils.splitFullName("android@lemmy.world"));
        assertArrayEquals(new String[]{"sample", "127.0.0.1:19131"}, LemmyUtils.splitFullName("sample@127.0.0.1:19131"));
        assertArrayEquals(new String[]{"android", ""}, LemmyUtils.splitFullName("android"));
    }
}
