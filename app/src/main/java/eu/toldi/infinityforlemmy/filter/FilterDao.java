package eu.toldi.infinityforlemmy.filter;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Upsert;

import java.util.List;

@Dao
public abstract class FilterDao {
    @Query("SELECT * FROM post_filters ORDER BY name COLLATE NOCASE")
    public abstract LiveData<List<PostFilter>> observePostFilters();

    @Query("SELECT * FROM comment_filters ORDER BY name COLLATE NOCASE")
    public abstract LiveData<List<CommentFilter>> observeCommentFilters();

    @Query("SELECT * FROM post_filters")
    public abstract List<PostFilter> getPostFilters();

    @Query("SELECT * FROM comment_filters")
    public abstract List<CommentFilter> getCommentFilters();

    @Upsert
    public abstract void savePostFilters(List<PostFilter> filters);

    @Upsert
    public abstract void saveCommentFilters(List<CommentFilter> filters);

    @Upsert
    abstract void savePostFilter(PostFilter filter);

    @Upsert
    abstract void saveCommentFilter(CommentFilter filter);

    @Query("DELETE FROM post_filters WHERE name = :name")
    abstract void deletePostFilter(String name);

    @Query("DELETE FROM comment_filters WHERE name = :name")
    abstract void deleteCommentFilter(String name);

    @Query("SELECT EXISTS (SELECT 1 FROM post_filters WHERE name = :name)")
    abstract boolean hasPostFilter(String name);

    @Query("SELECT EXISTS (SELECT 1 FROM comment_filters WHERE name = :name)")
    abstract boolean hasCommentFilter(String name);

    public void delete(Filter filter) {
        if (filter instanceof PostFilter) {
            deletePostFilter(filter.name);
        } else {
            deleteCommentFilter(filter.name);
        }
    }

    /**
     * Saves a new filter, or one that was changed.
     *
     * @param oldName null for a new filter
     * @return false if another filter has that name
     */
    @Transaction
    public boolean save(Filter filter, @Nullable String oldName) {
        boolean isPostFilter = filter instanceof PostFilter;
        if (!filter.name.equals(oldName)) {
            if (isPostFilter ? hasPostFilter(filter.name) : hasCommentFilter(filter.name)) {
                return false;
            } else if (oldName != null) {
                if (isPostFilter) {
                    deletePostFilter(oldName);
                } else {
                    deleteCommentFilter(oldName);
                }
            }
        }
        if (isPostFilter) {
            savePostFilter((PostFilter) filter);
        } else {
            saveCommentFilter((CommentFilter) filter);
        }
        return true;
    }
}
