package eu.toldi.infinityforlemmy.subreddit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.json.JSONObject;
import org.junit.Test;

public class ParseSubredditDataTest {
    private static final String COMMUNITY = "{\"id\":3,\"name\":\"linux\",\"title\":\"Linux\",\"description\":null,"
            + "\"removed\":false,\"published\":\"2023-06-01T10:00:00Z\",\"deleted\":false,\"nsfw\":NSFW,"
            + "\"actor_id\":\"https://other.test/c/linux\",\"local\":false,\"icon\":null,\"hidden\":false,"
            + "\"posting_restricted_to_mods\":false,\"instance_id\":7}";
    private static final String COUNTS = "{\"subscribers\":1200,\"users_active_month\":80,\"posts\":5,\"comments\":6}";

    private static JSONObject view(boolean nsfw, String subscribed) throws Exception {
        return new JSONObject("{\"community\":" + COMMUNITY.replace("NSFW", String.valueOf(nsfw)) + ",\"counts\":" + COUNTS
                + (subscribed == null ? "" : ",\"subscribed\":\"" + subscribed + "\"") + ",\"blocked\":false}");
    }

    @Test
    public void readsACommunityView() throws Exception {
        SubredditData community = ParseSubredditData.parseSubredditData(view(false, "Pending"), false);
        assertNotNull(community);
        assertEquals("linux@other.test", community.getFullName());
        assertEquals("Linux", community.getTitle());
        assertEquals("", community.getIconUrl());
        assertEquals(1200, community.getNSubscribers());
        assertEquals(80, community.getCommunityStats().getActiveUsers());
        assertEquals(CommunitySubscription.State.PENDING, community.getSubscription());
    }

    @Test
    public void readsTheSubscription() throws Exception {
        assertEquals(CommunitySubscription.State.SUBSCRIBED, CommunitySubscription.State.read(view(false, "Subscribed")));
        assertEquals(CommunitySubscription.State.NOT_SUBSCRIBED, CommunitySubscription.State.read(view(false, "NotSubscribed")));
        // Without an account some instances leave the field out.
        assertEquals(CommunitySubscription.State.NOT_SUBSCRIBED, CommunitySubscription.State.read(view(false, null)));
    }

    @Test
    public void leavesOutNsfwCommunitiesUnlessWanted() throws Exception {
        assertNull(ParseSubredditData.parseSubredditData(view(true, "Subscribed"), false));
        assertNotNull(ParseSubredditData.parseSubredditData(view(true, "Subscribed"), true));

        String list = "{\"communities\":[" + view(true, null) + "," + view(false, null) + "]}";
        assertEquals(1, ParseSubredditData.readCommunities(list, false).size());
        assertEquals(2, ParseSubredditData.readCommunities(list, true).size());
    }

    @Test
    public void readsTheModeratorsOfACommunity() throws Exception {
        SubredditData community = ParseSubredditData.readCommunity("{\"community_view\":" + view(true, "Subscribed")
                + ",\"moderators\":[{\"moderator\":{\"id\":9,\"name\":\"ann\",\"actor_id\":\"https://home.test/u/ann\","
                + "\"avatar\":null}}]}");
        assertEquals(1, community.getModerators().size());
        assertEquals("ann@home.test", community.getModerators().get(0).getQualifiedName());
        assertEquals("ann", community.getModerators().get(0).getDisplayName());
    }
}
