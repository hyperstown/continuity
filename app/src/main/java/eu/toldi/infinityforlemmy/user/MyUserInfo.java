package eu.toldi.infinityforlemmy.user;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import eu.toldi.infinityforlemmy.utils.JSONUtils;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;

/** What an instance tells an account about itself: the "my_user" part of the site. */
public class MyUserInfo {

    private interface Reader<T> {
        T read(JSONObject item) throws JSONException;
    }

    private final JSONObject user;
    private final JSONObject person;
    private final String name;
    private final String qualifiedName;
    private final boolean admin;
    private final String defaultSortType;

    private MyUserInfo(JSONObject user) throws JSONException {
        this.user = user;
        JSONObject view = user.getJSONObject("local_user_view");
        person = view.getJSONObject("person");
        name = person.getString("name");
        qualifiedName = LemmyUtils.fullName(name, person.getString("actor_id"));
        // Lemmy 0.19 reports the role on the local user; older versions put it on the person.
        JSONObject localUser = view.optJSONObject("local_user");
        admin = localUser != null && localUser.optBoolean("admin") || person.optBoolean("admin");
        defaultSortType = localUser == null ? null : JSONUtils.text(localUser, "default_sort_type", null);
    }

    @Nullable
    public static MyUserInfo parse(@Nullable JSONObject user) throws JSONException {
        return user == null ? null : new MyUserInfo(user);
    }

    /** Whether the signed-in user administers their instance. */
    public boolean isAdmin() {
        return admin;
    }

    /** The order that the account has chosen for lists of posts, as Lemmy names it, or null. */
    @Nullable
    public String getDefaultSortType() {
        return defaultSortType;
    }

    public String getQualifiedName() {
        return qualifiedName;
    }

    public String getName() {
        return name;
    }

    public String getDisplayName() {
        return JSONUtils.text(person, "display_name", name);
    }

    public String getProfileImageUrl() {
        return JSONUtils.text(person, "avatar");
    }

    public String getBannerImageUrl() {
        return JSONUtils.text(person, "banner");
    }

    /** All subscriptions, as rows of the given account. */
    public List<SubscribedSubredditData> getSubscriptions(String accountName) {
        return readList("follows", item -> {
            JSONObject community = item.getJSONObject("community");
            String communityName = community.getString("name");
            return new SubscribedSubredditData(community.getInt("id"), JSONUtils.text(community, "title", communityName),
                    LemmyUtils.fullName(communityName, community.getString("actor_id")), JSONUtils.text(community, "icon"),
                    accountName, false);
        });
    }

    /** The full names of the communities that the account moderates. */
    public Set<String> getModeratedCommunities() {
        return new HashSet<>(readList("moderates", item -> {
            JSONObject community = item.getJSONObject("community");
            return LemmyUtils.fullName(community.getString("name"), community.getString("actor_id"));
        }));
    }

    /** Everything that the account does not want to see, as rows of the given account. */
    public List<Block> getBlocks(String accountName) {
        List<Block> blocks = readList("person_blocks", item -> readBlock(accountName, Block.Kind.USER,
                item.getJSONObject("target"), "display_name", "avatar"));
        blocks.addAll(readList("community_blocks", item -> readBlock(accountName, Block.Kind.COMMUNITY,
                item.getJSONObject("community"), "title", "icon")));
        blocks.addAll(readList("instance_blocks", item -> {
            JSONObject instance = item.getJSONObject("instance");
            // Instances that run other software have no site.
            JSONObject site = item.optJSONObject("site");
            return new Block(accountName, Block.Kind.INSTANCE, instance.getInt("id"),
                    site == null ? null : JSONUtils.text(site, "name", null), instance.getString("domain"),
                    site == null ? null : JSONUtils.text(site, "icon", null));
        }));
        return blocks;
    }

    private static Block readBlock(String accountName, Block.Kind kind, JSONObject blocked, String nameKey, String iconKey) throws JSONException {
        String name = blocked.getString("name");
        return new Block(accountName, kind, blocked.getInt("id"), JSONUtils.text(blocked, nameKey, name),
                LemmyUtils.fullName(name, blocked.getString("actor_id")), JSONUtils.text(blocked, iconKey, null));
    }

    private <T> List<T> readList(String key, Reader<T> reader) {
        List<T> list = new ArrayList<>();
        JSONArray items = user.optJSONArray(key);
        for (int i = 0; items != null && i < items.length(); i++) {
            try {
                list.add(reader.read(items.getJSONObject(i)));
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return list;
    }
}
