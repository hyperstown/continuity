package eu.toldi.infinityforlemmy.multireddit;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Query;
import androidx.room.Upsert;

import java.util.List;

@Dao
public interface MultiRedditDao {
    /** Does not replace the row of a known group: that would delete its communities. */
    @Upsert
    void insert(MultiReddit multiReddit);

    @Upsert
    void insertAll(List<MultiReddit> multiReddits);

    @Query("UPDATE multi_reddits SET is_favorite = :favorite WHERE path = :path AND username = :username")
    void setFavorite(String path, String username, boolean favorite);

    @Query("SELECT * FROM multi_reddits WHERE username = :username AND display_name LIKE '%' || :searchQuery || '%' ORDER BY name COLLATE NOCASE ASC")
    LiveData<List<MultiReddit>> getAllMultiRedditsWithSearchQuery(String username, String searchQuery);

    @Query("SELECT * FROM multi_reddits WHERE username = :username ORDER BY name COLLATE NOCASE ASC")
    List<MultiReddit> getAllMultiRedditsList(String username);

    @Query("SELECT * FROM multi_reddits WHERE username = :username AND is_favorite AND display_name LIKE '%' || :searchQuery || '%' ORDER BY name COLLATE NOCASE ASC")
    LiveData<List<MultiReddit>> getAllFavoriteMultiRedditsWithSearchQuery(String username, String searchQuery);

    @Query("SELECT * FROM multi_reddits WHERE path = :path AND username = :username COLLATE NOCASE LIMIT 1")
    MultiReddit getMultiReddit(String path, String username);

    @Query("DELETE FROM multi_reddits WHERE name = :name AND username = :username")
    void deleteMultiReddit(String name, String username);

    @Query("DELETE FROM multi_reddits WHERE path = :path")
    void anonymousDeleteMultiReddit(String path);

    @Query("DELETE FROM multi_reddits WHERE username = :username")
    void deleteAllUserMultiReddits(String username);
}
