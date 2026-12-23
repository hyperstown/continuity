package eu.toldi.infinityforlemmy.user;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface UserDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(UserData userData);

    /** The table is only a cache: it starts again when it gets large. */
    default void store(UserData userData) {
        if (getNUsers() > 10000) {
            deleteAllUsers();
        }
        insert(userData);
    }

    @Query("SELECT COUNT(*) FROM users")
    int getNUsers();

    @Query("DELETE FROM users")
    void deleteAllUsers();

    // The rest of a user's address depends on the software there, for example https://lemmy.world/u/name or
    // https://mastodon.social/users/name.
    @Query("SELECT * FROM users WHERE name = :name COLLATE NOCASE AND actor_id LIKE '%://' || :host || '/%' LIMIT 1")
    UserData getUserData(String name, String host);
}
