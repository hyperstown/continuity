package eu.toldi.infinityforlemmy.blocks;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface BlockDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(Block block);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<Block> blocks);

    @Query("SELECT * FROM blocks WHERE account_name = :accountName AND kind = :kind AND (name LIKE '%' || :query || '%' OR full_name LIKE '%' || :query || '%') ORDER BY full_name COLLATE NOCASE")
    LiveData<List<Block>> find(String accountName, Block.Kind kind, String query);

    @Query("SELECT EXISTS (SELECT 1 FROM blocks WHERE account_name = :accountName AND kind = :kind AND full_name = :fullName COLLATE NOCASE)")
    LiveData<Boolean> isBlocked(String accountName, Block.Kind kind, String fullName);

    @Query("DELETE FROM blocks WHERE account_name = :accountName AND kind = :kind AND id = :id")
    void delete(String accountName, Block.Kind kind, int id);

    @Query("DELETE FROM blocks WHERE account_name = :accountName")
    void deleteAll(String accountName);
}
