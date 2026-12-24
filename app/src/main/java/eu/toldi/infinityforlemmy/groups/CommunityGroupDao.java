package eu.toldi.infinityforlemmy.groups;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Upsert;

import java.util.List;

import eu.toldi.infinityforlemmy.postfilter.PostFilterUsage;

@Dao
public abstract class CommunityGroupDao {
    @Upsert
    public abstract void save(CommunityGroup group);

    @Upsert
    public abstract void save(List<CommunityGroup> groups);

    @Query("UPDATE community_groups SET is_favorite = :isFavorite WHERE owner = :owner AND id = :id")
    public abstract void setFavorite(String owner, String id, boolean isFavorite);

    @Query("DELETE FROM community_groups WHERE owner = :owner AND id = :id")
    abstract void remove(String owner, String id);

    /** Two accounts can have groups with the same id, if they are from an older version. */
    @Query("DELETE FROM post_filter_usage WHERE usage = " + PostFilterUsage.MULTIREDDIT_TYPE
            + " AND name_of_usage = :id AND name_of_usage NOT IN (SELECT id FROM community_groups)")
    abstract void forgetFilters(String id);

    /** Deletes the group, and for which post filters it was chosen. */
    @Transaction
    public void delete(String owner, String id) {
        remove(owner, id);
        forgetFilters(id);
    }

    /** @return the group with the community in it; null if there is no such group */
    @Nullable
    @Transaction
    public CommunityGroup add(String owner, String id, String community) {
        CommunityGroup group = find(owner, id);
        if (group != null && !group.contains(community)) {
            List<String> communities = group.listCommunities();
            communities.add(community);
            group = group.change(group.name, group.description, communities);
            save(group);
        }
        return group;
    }

    @Nullable
    @Query("SELECT * FROM community_groups WHERE owner = :owner AND id = :id")
    public abstract CommunityGroup find(String owner, String id);

    /** The group, and null when it is deleted. */
    @Query("SELECT * FROM community_groups WHERE owner = :owner AND id = :id")
    public abstract LiveData<CommunityGroup> observe(String owner, String id);

    /** @param part of the name; empty for all groups */
    @Query("SELECT * FROM community_groups WHERE owner = :owner AND name LIKE '%' || :part || '%' ORDER BY name COLLATE NOCASE")
    public abstract LiveData<List<CommunityGroup>> observeAll(String owner, String part);

    /** The groups of all accounts. */
    @Query("SELECT * FROM community_groups")
    public abstract List<CommunityGroup> getAll();
}
