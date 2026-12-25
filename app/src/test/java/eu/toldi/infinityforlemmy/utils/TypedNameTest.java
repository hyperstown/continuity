package eu.toldi.infinityforlemmy.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class TypedNameTest {

    private static void check(String text, String fullName, boolean canBeCommunity, boolean canBePerson, boolean isAddress) {
        assertEquals(text, new TypedName(fullName, canBeCommunity, canBePerson, isAddress), TypedName.read(text));
    }

    @Test
    public void namesWithoutSignCanBeBoth() {
        check("tea", "tea", true, true, false);
        check(" tea@example.org ", "tea@example.org", true, true, false);
        check("tea-time_2.0@localhost:8536", "tea-time_2.0@localhost:8536", true, true, false);
        check("чай", "чай", true, true, false);
    }

    @Test
    public void signsTellWhatIsMeant() {
        check("!tea", "tea", true, false, false);
        check("!tea@example.org", "tea@example.org", true, false, true);
        check("@tea@example.org", "tea@example.org", false, true, true);
        check("c/tea", "tea", true, false, true);
        check("/c/tea@example.org", "tea@example.org", true, false, true);
        check("u/tea", "tea", false, true, true);
        check("/u/tea@example.org", "tea@example.org", false, true, true);
    }

    @Test
    public void otherTextsAreNoNames() {
        for (String text : new String[]{"", " ", "!", "@", "c/", "u/", "tea time", "tea?", "a@b@c", "tea@", "https://example.org/c/tea",
                "example.org/post/1", "!!tea"}) {
            assertNull(text, TypedName.read(text));
        }
    }

    @Test
    public void instancesSearchForTheNameAlone() {
        assertEquals("tea", TypedName.read("!tea@example.org").getName());
        assertEquals("tea", TypedName.read("tea").getName());
    }
}
