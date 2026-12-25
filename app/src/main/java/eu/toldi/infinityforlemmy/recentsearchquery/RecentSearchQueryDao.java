package eu.toldi.infinityforlemmy.recentsearchquery;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.Collections;
import java.util.List;

@Dao
public interface RecentSearchQueryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(List<RecentSearchQuery> searches);

    @Query("DELETE FROM recent_search_queries WHERE username = :username AND search_query NOT IN "
            + "(SELECT search_query FROM recent_search_queries WHERE username = :username ORDER BY time DESC LIMIT 5)")
    void deleteAllButTheLatest(String username);

    /** Keeps the search, and the four before it. */
    @Transaction
    default void remember(RecentSearchQuery search) {
        insert(Collections.singletonList(search));
        deleteAllButTheLatest(search.getUsername());
    }

    @Query("SELECT * FROM recent_search_queries WHERE username = :username ORDER BY time DESC")
    LiveData<List<RecentSearchQuery>> observe(String username);

    @Delete
    void delete(List<RecentSearchQuery> searches);
}
