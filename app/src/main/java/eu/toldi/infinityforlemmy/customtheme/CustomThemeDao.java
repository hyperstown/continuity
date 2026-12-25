package eu.toldi.infinityforlemmy.customtheme;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface CustomThemeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(CustomTheme theme);

    @Query("SELECT * FROM custom_themes ORDER BY name COLLATE NOCASE")
    LiveData<List<CustomTheme>> getAllCustomThemes();

    @Query("SELECT * FROM custom_themes")
    List<CustomTheme> getAllCustomThemesList();

    @Query("SELECT * FROM custom_themes WHERE is_light_theme = 1 LIMIT 1")
    LiveData<CustomTheme> getLightCustomThemeLiveData();

    @Query("SELECT * FROM custom_themes WHERE is_dark_theme = 1 LIMIT 1")
    LiveData<CustomTheme> getDarkCustomThemeLiveData();

    @Query("SELECT * FROM custom_themes WHERE is_amoled_theme = 1 LIMIT 1")
    LiveData<CustomTheme> getAmoledCustomThemeLiveData();

    @Nullable
    @Query("SELECT * FROM custom_themes WHERE name = :name COLLATE NOCASE LIMIT 1")
    CustomTheme getCustomTheme(String name);

    /** @param type one of those of {@link CustomThemeWrapper} */
    default void stopUsing(int type) {
        if (type == CustomThemeWrapper.DARK) {
            unsetDarkTheme();
        } else if (type == CustomThemeWrapper.AMOLED) {
            unsetAmoledTheme();
        } else {
            unsetLightTheme();
        }
    }

    @Query("UPDATE custom_themes SET is_light_theme = 0 WHERE is_light_theme = 1")
    void unsetLightTheme();

    @Query("UPDATE custom_themes SET is_dark_theme = 0 WHERE is_dark_theme = 1")
    void unsetDarkTheme();

    @Query("UPDATE custom_themes SET is_amoled_theme = 0 WHERE is_amoled_theme = 1")
    void unsetAmoledTheme();

    @Query("DELETE FROM custom_themes WHERE name = :name")
    void deleteCustomTheme(String name);

    @Query("DELETE FROM custom_themes")
    void deleteAll();
}
