package eu.toldi.infinityforlemmy.groups;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Communities whose posts an account reads as one feed. Lemmy does not know such groups. They exist only on this device, so
 * they stay on it when the account signs out.
 */
@Entity(tableName = "community_groups", primaryKeys = {"owner", "id"})
public final class CommunityGroup {
    private static final String SEPARATOR = ",";

    /** The full name of the account, or "-" for someone without one. */
    @NonNull
    public final String owner;
    /** Stays the same when the group changes: the settings of its feed are stored under it. */
    @NonNull
    public final String id;
    @NonNull
    public final String name;
    @NonNull
    public final String description;
    @ColumnInfo(name = "is_favorite")
    public final boolean isFavorite;
    /** The full names of the communities with commas in between, see {@link #listCommunities}. */
    @NonNull
    public final String communities;

    public CommunityGroup(@NonNull String owner, @NonNull String id, @NonNull String name, @NonNull String description,
                          boolean isFavorite, @NonNull String communities) {
        this.owner = owner;
        this.id = id;
        this.name = name;
        this.description = description;
        this.isFavorite = isFavorite;
        this.communities = communities;
    }

    /** A new group without a name. */
    public static CommunityGroup create(@NonNull String owner) {
        return new CommunityGroup(owner, UUID.randomUUID().toString(), "", "", false, "");
    }

    /** The same group with other contents. */
    public CommunityGroup change(@NonNull String newName, @NonNull String newDescription, @NonNull List<String> newCommunities) {
        return new CommunityGroup(owner, id, newName, newDescription, isFavorite, join(newCommunities));
    }

    /** The full names of the communities, such as android@lemmy.world. */
    @NonNull
    public List<String> listCommunities() {
        List<String> names = new ArrayList<>();
        for (String name : communities.split(SEPARATOR)) {
            if (!name.isEmpty()) {
                names.add(name);
            }
        }
        return names;
    }

    /** Whether the group has this community already. Names are the same in upper and lower case. */
    public boolean contains(@NonNull String fullName) {
        for (String name : listCommunities()) {
            if (name.equalsIgnoreCase(fullName)) {
                return true;
            }
        }
        return false;
    }

    private static String join(List<String> names) {
        StringBuilder joined = new StringBuilder();
        for (String name : names) {
            joined.append(joined.length() == 0 ? "" : SEPARATOR).append(name);
        }
        return joined.toString();
    }

    /** What a backup holds of the group. */
    @NonNull
    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("owner", owner).put("id", id).put("name", name).put("description", description)
                .put("isFavorite", isFavorite).put("communities", communities);
    }

    /** @param json from a backup. Older versions had no id: the names of the communities, the "path", stood for the group. */
    @NonNull
    public static CommunityGroup fromJson(@NonNull JSONObject json) throws JSONException {
        String id = json.has("path") ? json.getString("path") : json.getString("id");
        return new CommunityGroup(json.optString("owner", "-"), id, json.getString("name"), json.optString("description"),
                json.optBoolean("isFavorite"), json.optString("communities", id));
    }
}
