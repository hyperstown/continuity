package eu.toldi.infinityforlemmy.subreddit;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface SubredditDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(SubredditData SubredditData);

    @Query("DELETE FROM subreddits")
    void deleteAllSubreddits();

    // The rest of a community's address depends on the software there: https://lemmy.world/c/android,
    // https://fedia.io/m/android or https://tilvids.com/video-channels/android.
    @Query("SELECT * FROM subreddits WHERE name = :name COLLATE NOCASE AND actor_id LIKE '%://' || :host || '/%' LIMIT 1")
    LiveData<SubredditData> getSubredditLiveData(String name, String host);

    @Query("SELECT * FROM subreddits WHERE name = :name COLLATE NOCASE AND actor_id LIKE '%://' || :host || '/%' LIMIT 1")
    SubredditData getSubredditData(String name, String host);
}
