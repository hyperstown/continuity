package eu.toldi.infinityforlemmy.user;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.List;
import java.util.Set;

import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;

public class MyUserInfoTest {
    private static final String ME = "me@home.test";

    private static MyUserInfo user(String localUser, String lists) throws Exception {
        return MyUserInfo.parse(new JSONObject("{\"local_user_view\":{\"person\":{\"id\":1,\"name\":\"me\","
                + "\"display_name\":\"Me & Co\",\"actor_id\":\"https://home.test/u/me\",\"avatar\":null},"
                + "\"local_user\":" + localUser + "}" + lists + "}"));
    }

    @Test
    public void readsWhoIsSignedIn() throws Exception {
        MyUserInfo user = user("{\"admin\":true}", "");
        assertEquals("me", user.getName());
        assertEquals(ME, user.getQualifiedName());
        assertEquals("Me & Co", user.getDisplayName());
        assertEquals("", user.getProfileImageUrl());
        assertEquals("", user.getBannerImageUrl());
        assertTrue(user.isAdmin());
        assertFalse(user("{}", "").isAdmin());
        assertNull(MyUserInfo.parse(null));
    }

    @Test
    public void readsTheSubscriptions() throws Exception {
        List<SubscribedSubredditData> communities = user("{}", ",\"follows\":["
                + "{\"community\":{\"id\":3,\"name\":\"linux\",\"title\":\"Linux\",\"actor_id\":\"https://other.test/c/linux\",\"icon\":null}},"
                + "{\"community\":{\"id\":4}},"
                + "{\"community\":{\"id\":5,\"name\":\"tea\",\"title\":\"\",\"actor_id\":\"https://home.test/c/tea\"}}]").getSubscriptions(ME);
        // One that cannot be read does not lose the others.
        assertEquals(2, communities.size());
        assertEquals("linux@other.test", communities.get(0).getQualified_name());
        assertEquals("Linux", communities.get(0).getName());
        assertEquals("", communities.get(0).getIconUrl());
        assertEquals(ME, communities.get(0).getUsername());
        assertEquals("tea", communities.get(1).getName());
    }

    @Test
    public void readsTheModeratedCommunities() throws Exception {
        assertEquals(Set.of("linux@other.test", "tea@home.test"), user("{}", ",\"moderates\":["
                + "{\"community\":{\"id\":3,\"name\":\"linux\",\"actor_id\":\"https://other.test/c/linux\"},\"moderator\":{\"id\":1}},"
                + "{\"community\":{\"id\":5,\"name\":\"tea\",\"actor_id\":\"https://home.test/c/tea\"},\"moderator\":{\"id\":1}}]")
                .getModeratedCommunities());
        assertEquals(Set.of(), user("{}", "").getModeratedCommunities());
    }

    @Test
    public void readsTheBlocks() throws Exception {
        List<Block> blocks = user("{}", ",\"person_blocks\":[{\"target\":{\"id\":7,\"name\":\"bob\",\"actor_id\":\"https://other.test/u/bob\"}}],"
                + "\"community_blocks\":[{\"community\":{\"id\":3,\"name\":\"noise\",\"title\":\"Noise\",\"actor_id\":\"https://other.test/c/noise\",\"icon\":\"https://other.test/i.png\"}}],"
                + "\"instance_blocks\":[{\"instance\":{\"id\":3,\"domain\":\"spam.test\"},\"site\":null},"
                + "{\"instance\":{\"id\":9,\"domain\":\"loud.test\"},\"site\":{\"name\":\"Loud\"}}]").getBlocks(ME);
        assertEquals(4, blocks.size());
        assertBlock(blocks.get(0), Block.Kind.USER, 7, "bob", "bob@other.test", null);
        assertBlock(blocks.get(1), Block.Kind.COMMUNITY, 3, "Noise", "noise@other.test", "https://other.test/i.png");
        assertBlock(blocks.get(2), Block.Kind.INSTANCE, 3, null, "spam.test", null);
        assertBlock(blocks.get(3), Block.Kind.INSTANCE, 9, "Loud", "loud.test", null);
    }

    private static void assertBlock(Block block, Block.Kind kind, int id, String name, String fullName, String icon) {
        assertEquals(ME, block.accountName);
        assertEquals(kind, block.kind);
        assertEquals(id, block.id);
        assertEquals(name, block.name);
        assertEquals(fullName, block.fullName);
        assertEquals(icon, block.icon);
    }
}
