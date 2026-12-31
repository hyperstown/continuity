package eu.toldi.infinityforlemmy.user;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import androidx.preference.PreferenceManager;

import java.util.Locale;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

public final class UserTags {
    /** The preferences file holding tags. Settings backups include it. */
    public static final String PREFERENCES_FILE = "continuity_user_tags";

    private UserTags() {}

    public static String owner(Context context) {
        SharedPreferences active = context.getSharedPreferences(SharedPreferencesUtils.CURRENT_ACCOUNT_SHARED_PREFERENCES_FILE, Context.MODE_PRIVATE);
        return active.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, "");
    }

    private static SharedPreferences tags(Context context) {
        return context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE);
    }

    private static String key(String owner, String handle) {
        return (owner + "|" + handle).toLowerCase(Locale.ROOT);
    }

    public static String label(Context context, String owner, String handle) {
        return tags(context).getString(key(owner, handle), "");
    }

    public static void save(Context context, String owner, String handle, String text, int color) {
        String key = key(owner, handle);
        SharedPreferences.Editor edit = tags(context).edit();
        if (text.trim().isEmpty()) edit.remove(key).remove(key + "|color");
        else edit.putString(key, text.trim()).putInt(key + "|color", color);
        edit.apply();
    }

    public static int color(Context context, String owner, String handle) {
        return tags(context).getInt(key(owner, handle) + "|color", 0);
    }

    public static CharSequence display(Context context, CharSequence name, String handle) {
        if (handle == null || !PreferenceManager.getDefaultSharedPreferences(context).getBoolean(SharedPreferencesUtils.DISPLAY_USER_TAGS, true)) return name;
        String owner = owner(context);
        String label = label(context, owner, handle);
        if (label.isEmpty()) return name;
        SpannableStringBuilder display = new SpannableStringBuilder(name).append(" · ");
        int start = display.length();
        display.append(label);
        int color = color(context, owner, handle);
        if (color != 0) display.setSpan(new ForegroundColorSpan(color), start, display.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return display;
    }
}
