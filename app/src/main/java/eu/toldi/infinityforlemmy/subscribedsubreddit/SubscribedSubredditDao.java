package eu.toldi.infinityforlemmy.subscribedsubreddit;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface SubscribedSubredditDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(SubscribedSubredditData subscribedSubredditData);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<SubscribedSubredditData> subscribedSubredditDataList);

    @Delete
    void delete(SubscribedSubredditData subscribedSubredditData);

    @Query("UPDATE subscribed_subreddits SET is_favorite = :favorite WHERE id = :id AND username = :accountName")
    void setFavorite(int id, String accountName, boolean favorite);

    @Query("DELETE FROM subscribed_subreddits")
    void deleteAllSubscribedSubreddits();

    @Query("SELECT * from subscribed_subreddits WHERE username = :accountName AND (name LIKE '%' || :searchQuery || '%' OR qualified_name LIKE '%' || :searchQuery || '%') ORDER BY name COLLATE NOCASE ASC")
    LiveData<List<SubscribedSubredditData>> getAllSubscribedSubredditsWithSearchQuery(String accountName, String searchQuery);

    @Query("SELECT * from subscribed_subreddits WHERE username = :accountName COLLATE NOCASE ORDER BY name COLLATE NOCASE ASC")
    List<SubscribedSubredditData> getAllSubscribedSubredditsList(String accountName);

    @Query("SELECT * from subscribed_subreddits WHERE name = :subredditName COLLATE NOCASE AND username = :accountName COLLATE NOCASE LIMIT 1")
    SubscribedSubredditData getSubscribedSubreddit(String subredditName, String accountName);

    @Query("SELECT * from subscribed_subreddits WHERE qualified_name = :qualified_name COLLATE NOCASE AND username = :accountName COLLATE NOCASE LIMIT 1")
    SubscribedSubredditData getSubscribedSubredditByQualifiedName(String qualified_name, String accountName);

    /** Whether any account follows a community of the instance, which tells that there is an instance under that address. */
    @Query("SELECT EXISTS (SELECT 1 FROM subscribed_subreddits WHERE qualified_name LIKE '%@' || :host)")
    boolean hasCommunityOf(String host);

    @Query("DELETE FROM subscribed_subreddits WHERE qualified_name = :subredditName COLLATE NOCASE AND username = :accountName COLLATE NOCASE")
    void deleteSubscribedSubreddit(String subredditName, String accountName);

    @Query("SELECT * from subscribed_subreddits WHERE username = :accountName AND (name LIKE '%' || :searchQuery || '%' OR qualified_name LIKE '%' || :searchQuery || '%') AND is_favorite = 1 ORDER BY name COLLATE NOCASE ASC")
    LiveData<List<SubscribedSubredditData>> getAllFavoriteSubscribedSubredditsWithSearchQuery(String accountName, String searchQuery);
}
