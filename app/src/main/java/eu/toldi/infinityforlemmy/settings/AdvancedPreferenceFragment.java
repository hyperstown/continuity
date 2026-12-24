package eu.toldi.infinityforlemmy.settings;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.greenrobot.eventbus.EventBus;

import java.io.IOException;
import java.util.concurrent.Executor;

import javax.inject.Inject;
import javax.inject.Named;

import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.backup.SettingsBackup;
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat;
import eu.toldi.infinityforlemmy.events.RecreateActivityEvent;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/** Deletes what the app has stored, and resets, saves and restores its settings. */
public class AdvancedPreferenceFragment extends CustomFontPreferenceFragmentCompat {

    @Inject
    RedditDataRoomDatabase database;
    @Inject
    @Named("default")
    SharedPreferences settings;
    @Inject
    @Named("sort_type")
    SharedPreferences sortTypes;
    @Inject
    @Named("post_layout")
    SharedPreferences layouts;
    @Inject
    @Named("light_theme")
    SharedPreferences lightTheme;
    @Inject
    @Named("dark_theme")
    SharedPreferences darkTheme;
    @Inject
    @Named("amoled_theme")
    SharedPreferences amoledTheme;
    @Inject
    @Named("main_activity_tabs")
    SharedPreferences tabs;
    @Inject
    @Named("nsfw_and_spoiler")
    SharedPreferences nsfwSettings;
    @Inject
    @Named("bottom_app_bar")
    SharedPreferences bottomBar;
    @Inject
    @Named("navigation_drawer")
    SharedPreferences navigationDrawer;
    @Inject
    @Named("post_history")
    SharedPreferences history;
    @Inject
    @Named("post_details")
    SharedPreferences postDetails;
    @Inject
    Executor executor;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ActivityResultLauncher<Uri> backUp = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), folder -> {
                if (folder != null) {
                    backUp(folder);
                }
            });
    private final ActivityResultLauncher<String> restore = registerForActivityResult(
            new ActivityResultContracts.GetContent(), file -> {
                if (file != null) {
                    restore(file);
                }
            });

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.advanced_preferences, rootKey);
        ((Infinity) activity.getApplication()).getAppComponent().inject(this);

        confirm(SharedPreferencesUtils.DELETE_ALL_SUBREDDITS_DATA_IN_DATABASE, R.string.delete_all_communities_success, false,
                () -> database.subredditDao().deleteAllSubreddits());
        confirm(SharedPreferencesUtils.DELETE_ALL_USERS_DATA_IN_DATABASE, R.string.delete_all_users_success, false,
                () -> database.userDao().deleteAllUsers());
        confirm(SharedPreferencesUtils.DELETE_ALL_SORT_TYPE_DATA_IN_DATABASE, R.string.delete_all_sort_types_success, true,
                () -> clear(sortTypes));
        confirm(SharedPreferencesUtils.DELETE_ALL_POST_LAYOUT_DATA_IN_DATABASE, R.string.delete_all_post_layouts_success, true,
                () -> clear(layouts));
        confirm(SharedPreferencesUtils.DELETE_ALL_THEMES_IN_DATABASE, R.string.delete_all_themes_success, true, () -> {
            database.customThemeDao().deleteAllCustomThemes();
            clear(lightTheme, darkTheme, amoledTheme);
        });
        confirm(SharedPreferencesUtils.RESET_ALL_SETTINGS, R.string.reset_all_settings_success, true, () -> {
            boolean disableNsfwForever = settings.getBoolean(SharedPreferencesUtils.DISABLE_NSFW_FOREVER, false);
            clear(settings, tabs, nsfwSettings, bottomBar, navigationDrawer, history, postDetails);
            if (disableNsfwForever) {
                settings.edit().putBoolean(SharedPreferencesUtils.DISABLE_NSFW_FOREVER, true).apply();
            }
        });
        findPreference(SharedPreferencesUtils.BACKUP_SETTINGS).setOnPreferenceClickListener(preference -> pick(backUp, null));
        findPreference(SharedPreferencesUtils.RESTORE_SETTINGS).setOnPreferenceClickListener(
                preference -> pick(restore, "application/zip"));
    }

    private <T> boolean pick(ActivityResultLauncher<T> picker, @Nullable T input) {
        try {
            picker.launch(input);
        } catch (ActivityNotFoundException e) {
            show(activity.getApplicationContext(), R.string.no_app);
        }
        return true;
    }

    /** Asks before it does something, and then does it in the background. */
    private void confirm(String key, @StringRes int done, boolean changesScreens, Runnable action) {
        findPreference(key).setOnPreferenceClickListener(preference -> {
            new MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
                    .setTitle(preference.getTitle())
                    .setMessage(R.string.are_you_sure)
                    .setPositiveButton(R.string.yes, (dialog, which) -> {
                        Context context = activity.getApplicationContext();
                        executor.execute(() -> {
                            action.run();
                            show(context, done);
                            if (changesScreens) {
                                handler.post(() -> EventBus.getDefault().post(new RecreateActivityEvent()));
                            }
                        });
                    })
                    .setNegativeButton(R.string.no, null)
                    .show();
            return true;
        });
    }

    private static void clear(SharedPreferences... files) {
        for (SharedPreferences file : files) {
            file.edit().clear().apply();
        }
    }

    private void backUp(Uri folder) {
        Context context = activity.getApplicationContext();
        executor.execute(() -> {
            try {
                new SettingsBackup(context, database).save(folder);
                show(context, R.string.backup_settings_success);
            } catch (IOException e) {
                e.printStackTrace();
                show(context, R.string.create_zip_in_destination_directory_failed);
            }
        });
    }

    private void restore(Uri file) {
        Context context = activity.getApplicationContext();
        executor.execute(() -> {
            try {
                show(context, new SettingsBackup(context, database).restore(file) ? R.string.restore_settings_success
                        : R.string.restore_settings_partially_failed);
            } catch (IOException e) {
                e.printStackTrace();
                show(context, R.string.restore_settings_failed_file_corrupted);
            }
        });
    }

    private void show(Context context, @StringRes int message) {
        handler.post(() -> Toast.makeText(context, message, Toast.LENGTH_LONG).show());
    }
}
