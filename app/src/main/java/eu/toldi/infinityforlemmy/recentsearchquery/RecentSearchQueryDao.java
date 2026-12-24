package eu.toldi.infinityforlemmy.recentsearchquery;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.List;

@Dao
public interface RecentSearchQueryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(RecentSearchQuery recentSearchQuery);

    @Query("DELETE FROM recent_search_queries WHERE username = :username AND search_query NOT IN "
            + "(SELECT search_query FROM recent_search_queries WHERE username = :username ORDER BY time DESC LIMIT 5)")
    void deleteAllButTheLatest(String username);

    /** Keeps the search, and the four before it. */
    @Transaction
    default void remember(RecentSearchQuery search) {
        insert(search);
        deleteAllButTheLatest(search.getUsername());
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<RecentSearchQuery> recentSearchQueries);

    @Query("SELECT * FROM recent_search_queries WHERE username = :username ORDER BY time DESC")
    LiveData<List<RecentSearchQuery>> getAllRecentSearchQueriesLiveData(String username);

    @Query("SELECT * FROM recent_search_queries WHERE username = :username ORDER BY time DESC")
    List<RecentSearchQuery> getAllRecentSearchQueries(String username);

    @Query("DELETE FROM recent_search_queries WHERE username = :username")
    void deleteAllRecentSearchQueries(String username);

    @Delete
    void deleteRecentSearchQueries(RecentSearchQuery recentSearchQuery);
}
