package eu.toldi.infinityforlemmy.groups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class CommunityGroupTest {
    private static final CommunityGroup GROUP = new CommunityGroup("me@lemmy.world", "some-id", "Phones", "All about phones", true,
            "android@lemmy.world,fairphone@discuss.tchncs.de");

    @Test
    public void listsItsCommunities() {
        assertEquals(Arrays.asList("android@lemmy.world", "fairphone@discuss.tchncs.de"), GROUP.listCommunities());
        assertEquals(Collections.emptyList(), CommunityGroup.create("-").listCommunities());
    }

    @Test
    public void knowsItsCommunitiesInAnyCase() {
        assertTrue(GROUP.contains("Android@lemmy.world"));
        assertFalse(GROUP.contains("android@lemmy.ml"));
        assertFalse(GROUP.contains("phone@discuss.tchncs.de"));
    }

    @Test
    public void staysTheSameGroupWhenItChanges() {
        CommunityGroup changed = GROUP.change("Android", "", Collections.singletonList("android@lemmy.world"));
        assertEquals("some-id", changed.id);
        assertEquals("me@lemmy.world", changed.owner);
        assertTrue(changed.isFavorite);
        assertEquals("Android", changed.name);
        assertEquals("", changed.description);
        assertEquals(Collections.singletonList("android@lemmy.world"), changed.listCommunities());
    }

    @Test
    public void newGroupsHaveDifferentIds() {
        assertNotEquals(CommunityGroup.create("-").id, CommunityGroup.create("-").id);
    }

    @Test
    public void survivesABackup() throws JSONException {
        CommunityGroup restored = CommunityGroup.fromJson(new JSONObject(GROUP.toJson().toString()));
        assertEquals(GROUP.toJson().toString(), restored.toJson().toString());
        assertEquals(GROUP.listCommunities(), restored.listCommunities());
    }

    /** Before it had an id, a group was stored under the names of its communities. */
    @Test
    public void readsTheBackupsOfOlderVersions() throws JSONException {
        CommunityGroup restored = CommunityGroup.fromJson(new JSONObject("{\"path\": \"android@lemmy.world,linux@lemmy.ml\","
                + "\"displayName\": \"Tech\", \"name\": \"Tech\", \"owner\": \"-\", \"nSubscribers\": 0, \"createdUTC\": 0,"
                + "\"over18\": false, \"isSubscriber\": true, \"isFavorite\": true}"));
        assertEquals("-", restored.owner);
        assertEquals("android@lemmy.world,linux@lemmy.ml", restored.id);
        assertEquals("Tech", restored.name);
        assertEquals("", restored.description);
        assertTrue(restored.isFavorite);
        assertEquals(Arrays.asList("android@lemmy.world", "linux@lemmy.ml"), restored.listCommunities());
    }
}
