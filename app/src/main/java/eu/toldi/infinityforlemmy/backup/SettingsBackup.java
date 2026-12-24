package eu.toldi.infinityforlemmy.backup;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;
import androidx.preference.PreferenceManager;

import com.google.gson.Gson;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import org.apache.commons.io.FileUtils;
import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import eu.toldi.infinityforlemmy.BuildConfig;
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase;
import eu.toldi.infinityforlemmy.account.Account;
import eu.toldi.infinityforlemmy.comment.CommentDrafts;
import eu.toldi.infinityforlemmy.commentfilter.CommentFilter;
import eu.toldi.infinityforlemmy.commentfilter.CommentFilterUsage;
import eu.toldi.infinityforlemmy.customtheme.CustomTheme;
import eu.toldi.infinityforlemmy.groups.CommunityGroup;
import eu.toldi.infinityforlemmy.postfilter.PostFilter;
import eu.toldi.infinityforlemmy.postfilter.PostFilterUsage;
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData;
import eu.toldi.infinityforlemmy.user.UserTags;
import eu.toldi.infinityforlemmy.utils.CustomThemeSharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

/**
 * A file with the settings and with what only this device has: the communities someone without an account follows, groups,
 * themes and filters. It does not contain accounts. Its layout comes from Eternity, whose files can be restored too.
 */
public final class SettingsBackup {

    /** Not a secret, the settings screen shows it. Eternity's files have it too. */
    private static final char[] PASSWORD = "123321".toCharArray();

    private static final String DATABASE = "database";
    private static final String SUBSCRIPTIONS = "anonymous_subscribed_subreddits.json";
    private static final String GROUPS = "groups.json";
    /** Eternity's name for the groups. */
    private static final String OLD_GROUPS = "anonymous_multireddits.json";
    private static final String THEMES = "custom_themes.json";
    private static final String POST_FILTERS = "post_filters.json";
    private static final String POST_FILTER_USAGE = "post_filter_usage.json";
    private static final String COMMENT_FILTERS = "comment_filters.json";
    private static final String COMMENT_FILTER_USAGE = "comment_filter_usage.json";

    private interface Step {
        void run() throws IOException, JSONException;
    }

    private final Context context;
    private final RedditDataRoomDatabase database;
    private final Gson gson = new Gson();

    public SettingsBackup(Context context, RedditDataRoomDatabase database) {
        this.context = context.getApplicationContext();
        this.database = database;
    }

    /** The settings in a backup by the names of their files. */
    private Map<String, SharedPreferences> settings() {
        Map<String, SharedPreferences> settings = new LinkedHashMap<>();
        settings.put(SharedPreferencesUtils.DEFAULT_PREFERENCES_FILE, PreferenceManager.getDefaultSharedPreferences(context));
        for (String name : new String[]{
                CustomThemeSharedPreferencesUtils.LIGHT_THEME_SHARED_PREFERENCES_FILE,
                CustomThemeSharedPreferencesUtils.DARK_THEME_SHARED_PREFERENCES_FILE,
                CustomThemeSharedPreferencesUtils.AMOLED_THEME_SHARED_PREFERENCES_FILE,
                SharedPreferencesUtils.SORT_TYPE_SHARED_PREFERENCES_FILE,
                SharedPreferencesUtils.POST_LAYOUT_SHARED_PREFERENCES_FILE,
                SharedPreferencesUtils.MAIN_PAGE_TABS_SHARED_PREFERENCES_FILE,
                SharedPreferencesUtils.NSFW_AND_SPOILER_SHARED_PREFERENCES_FILE,
                SharedPreferencesUtils.BOTTOM_APP_BAR_SHARED_PREFERENCES_FILE,
                SharedPreferencesUtils.NAVIGATION_DRAWER_SHARED_PREFERENCES_FILE,
                SharedPreferencesUtils.POST_HISTORY_SHARED_PREFERENCES_FILE,
                SharedPreferencesUtils.POST_DETAILS_SHARED_PREFERENCES_FILE,
                UserTags.PREFERENCES_FILE,
                CommentDrafts.PREFERENCES_FILE}) {
            settings.put(name, context.getSharedPreferences(name, Context.MODE_PRIVATE));
        }
        return settings;
    }

    /**
     * Writes a new file into a folder that the user chose. Not for the main thread.
     *
     * @throws IOException if anything could not be saved; there is no file then
     */
    public void save(Uri folder) throws IOException {
        File work = createWorkFolder();
        try {
            File content = new File(work, BuildConfig.VERSION_NAME);
            for (Map.Entry<String, SharedPreferences> file : settings().entrySet()) {
                write(content, file.getKey() + ".json", SettingsFile.write(file.getValue().getAll()));
            }
            File tables = new File(content, DATABASE);
            write(tables, SUBSCRIPTIONS, gson.toJson(database.subscribedSubredditDao().getAllSubscribedSubredditsList("-")));
            JSONArray groups = new JSONArray();
            for (CommunityGroup group : database.communityGroupDao().getAll()) {
                groups.put(group.toJson());
            }
            write(tables, GROUPS, groups.toString());
            write(tables, THEMES, gson.toJson(database.customThemeDao().getAllCustomThemesList()));
            write(tables, POST_FILTERS, gson.toJson(database.postFilterDao().getAllPostFilters()));
            write(tables, POST_FILTER_USAGE, gson.toJson(database.postFilterUsageDao().getAllPostFilterUsageForBackup()));
            write(tables, COMMENT_FILTERS, gson.toJson(database.commentFilterDao().getAllCommentFilters()));
            write(tables, COMMENT_FILTER_USAGE, gson.toJson(database.commentFilterUsageDao().getAllCommentFilterUsageForBackup()));

            String name = "Continuity_Settings_Backup_v" + BuildConfig.VERSION_NAME + "-" + BuildConfig.VERSION_CODE + "-"
                    + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".zip";
            File file = new File(work, name);
            ZipParameters parameters = new ZipParameters();
            parameters.setEncryptFiles(true);
            parameters.setEncryptionMethod(EncryptionMethod.AES);
            try (ZipFile zip = new ZipFile(file, PASSWORD)) {
                zip.addFolder(content, parameters);
            }
            copyTo(folder, file);
        } catch (JSONException | RuntimeException e) {
            throw new IOException(e);
        } finally {
            FileUtils.deleteQuietly(work);
        }
    }

    private void copyTo(Uri folder, File file) throws IOException {
        DocumentFile directory = DocumentFile.fromTreeUri(context, folder);
        DocumentFile copy = directory == null ? null : directory.createFile("application/zip", file.getName());
        if (copy == null) {
            throw new FileNotFoundException(folder.toString());
        }
        try (OutputStream output = context.getContentResolver().openOutputStream(copy.getUri())) {
            FileUtils.copyFile(file, output);
        } catch (IOException | RuntimeException e) {
            copy.delete();
            throw e;
        }
    }

    /**
     * Takes over what a file contains. Not for the main thread.
     *
     * @return whether that worked for everything in it
     * @throws IOException if it is not a backup
     */
    public boolean restore(Uri source) throws IOException {
        File work = createWorkFolder();
        try {
            File file = new File(work, "backup.zip");
            try (InputStream input = context.getContentResolver().openInputStream(source)) {
                FileUtils.copyInputStreamToFile(input, file);
            }
            File extracted = new File(work, "extracted");
            try (ZipFile zip = new ZipFile(file, PASSWORD)) {
                zip.extractAll(extracted.getPath());
            }
            // One folder that is named after the version that saved it.
            File[] folders = extracted.listFiles(File::isDirectory);
            if (folders == null || folders.length != 1) {
                throw new IOException("Not a backup");
            }
            return restoreFrom(folders[0]);
        } catch (RuntimeException e) {
            throw new IOException(e);
        } finally {
            FileUtils.deleteQuietly(work);
        }
    }

    private boolean restoreFrom(File content) {
        boolean restored = true;
        for (Map.Entry<String, SharedPreferences> settings : settings().entrySet()) {
            File file = new File(content, settings.getKey() + ".json");
            File oldFile = new File(content, settings.getKey() + ".txt");
            if (file.exists()) {
                restored &= succeeds(() -> SettingsFile.apply(SettingsFile.read(read(file)), settings.getValue()));
            } else if (oldFile.exists()) {
                restored &= succeeds(() -> SettingsFile.apply(SettingsFile.readObject(new FileInputStream(oldFile)), settings.getValue()));
            }
        }

        File tables = new File(content, DATABASE);
        if (!database.accountDao().isAnonymousAccountInserted()) {
            database.accountDao().insert(Account.getAnonymousAccount());
        }
        restored &= restore(tables, SUBSCRIPTIONS, SubscribedSubredditData[].class, database.subscribedSubredditDao()::insertAll);
        restored &= restoreGroups(new File(tables, GROUPS)) && restoreGroups(new File(tables, OLD_GROUPS));
        restored &= restore(tables, THEMES, CustomTheme[].class, database.customThemeDao()::insertAll);
        // What a filter is used for depends on the filter.
        restored &= restore(tables, POST_FILTERS, PostFilter[].class, database.postFilterDao()::insertAll)
                && restore(tables, POST_FILTER_USAGE, PostFilterUsage[].class, database.postFilterUsageDao()::insertAll);
        restored &= restore(tables, COMMENT_FILTERS, CommentFilter[].class, database.commentFilterDao()::insertAll)
                && restore(tables, COMMENT_FILTER_USAGE, CommentFilterUsage[].class, database.commentFilterUsageDao()::insertAll);
        return restored;
    }

    private interface Insert<T> {
        void run(List<T> rows);
    }

    private <T> boolean restore(File folder, String name, Class<T[]> rows, Insert<T> insert) {
        File file = new File(folder, name);
        return !file.exists() || succeeds(() -> insert.run(Arrays.asList(gson.fromJson(read(file), rows))));
    }

    private boolean restoreGroups(File file) {
        return !file.exists() || succeeds(() -> {
            JSONArray stored = new JSONArray(read(file));
            List<CommunityGroup> groups = new ArrayList<>();
            for (int i = 0; i < stored.length(); i++) {
                groups.add(CommunityGroup.fromJson(stored.getJSONObject(i)));
            }
            database.communityGroupDao().save(groups);
        });
    }

    /** One damaged part does not keep the others from being restored. */
    private static boolean succeeds(Step step) {
        try {
            step.run();
            return true;
        } catch (IOException | JSONException | RuntimeException e) {
            e.printStackTrace();
            return false;
        }
    }

    private File createWorkFolder() throws IOException {
        File folder = new File(context.getCacheDir(), "backup");
        FileUtils.deleteQuietly(folder);
        FileUtils.forceMkdir(folder);
        return folder;
    }

    private static void write(File folder, String name, String text) throws IOException {
        FileUtils.writeStringToFile(new File(folder, name), text, StandardCharsets.UTF_8);
    }

    private static String read(File file) throws IOException {
        return FileUtils.readFileToString(file, StandardCharsets.UTF_8);
    }
}
