package eu.toldi.infinityforlemmy.subreddit;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import eu.toldi.infinityforlemmy.community.CommunityStats;
import eu.toldi.infinityforlemmy.user.BasicUserInfo;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

public class ParseSubredditData {

    /** Reads the answer of GET /community: the community with its moderators and languages. */
    public static SubredditData readCommunity(String body) throws JSONException {
        JSONObject response = new JSONObject(body);
        SubredditData community = parseSubredditData(response.getJSONObject("community_view"), true);
        JSONArray moderators = response.getJSONArray("moderators");
        for (int i = 0; i < moderators.length(); i++) {
            JSONObject moderator = moderators.getJSONObject(i).getJSONObject("moderator");
            String name = moderator.getString("name");
            community.addModerator(new BasicUserInfo(moderator.getInt("id"), name,
                    LemmyUtils.fullName(name, moderator.getString("actor_id")), JSONUtils.text(moderator, "avatar"),
                    JSONUtils.text(moderator, "display_name", name)));
        }
        JSONArray languages = response.optJSONArray("discussion_languages");
        for (int i = 0; languages != null && i < languages.length(); i++) {
            community.getLanguages().add(languages.getInt(i));
        }
        return community;
    }

    /** Reads the communities of a search or a community list, without NSFW ones unless they are wanted. */
    public static List<SubredditData> readCommunities(String body, boolean nsfw) throws JSONException {
        JSONArray views = new JSONObject(body).getJSONArray("communities");
        List<SubredditData> communities = new ArrayList<>();
        for (int i = 0; i < views.length(); i++) {
            SubredditData community = parseSubredditData(views.getJSONObject(i), nsfw);
            if (community != null) {
                communities.add(community);
            }
        }
        return communities;
    }

    /** Reads a community view, or null for an NSFW community while those are not wanted. */
    @Nullable
    public static SubredditData parseSubredditData(JSONObject view, boolean nsfw) throws JSONException {
        JSONObject community = view.getJSONObject("community");
        boolean isNSFW = community.getBoolean("nsfw");
        if (!nsfw && isNSFW) {
            return null;
        }

        String name = community.getString("name");
        int subscribers = 0;
        CommunityStats stats = null;
        JSONObject counts = view.optJSONObject("counts");
        if (counts != null) {
            subscribers = counts.getInt("subscribers");
            stats = new CommunityStats(subscribers, counts.getInt("users_active_month"), counts.getInt("posts"), counts.getInt("comments"));
        }
        SubredditData data = new SubredditData(community.getInt("id"), name, JSONUtils.text(community, "title", name),
                JSONUtils.text(community, "description").trim(), community.getBoolean("removed"),
                community.getString("published"), JSONUtils.text(community, "updated"), community.getBoolean("deleted"),
                isNSFW, community.getString("actor_id"), community.getBoolean("local"), JSONUtils.text(community, "icon"),
                JSONUtils.text(community, "banner"), community.getBoolean("hidden"),
                community.getBoolean("posting_restricted_to_mods"), community.getInt("instance_id"), subscribers,
                // Lists of blocked communities leave the field out.
                view.optBoolean("blocked", true), stats);
        data.setSubscription(CommunitySubscription.State.read(view));
        return data;
    }
}
