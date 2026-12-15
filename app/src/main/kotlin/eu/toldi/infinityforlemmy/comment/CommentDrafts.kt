package eu.toldi.infinityforlemmy.comment

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Unsent replies and comment edits, kept per account and instance so a composer can offer them again.
 * Drafts older than 30 days are discarded.
 */
object CommentDrafts {
    const val PREFERENCES_FILE = "continuity_comment_drafts"
    const val REPLY = "reply"
    const val EDIT = "edit"
    private const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000

    /** A draft key for a reply to a post or comment, or an edit of a comment, as seen from [instance]. */
    @JvmStatic
    fun key(account: String?, instance: String?, type: String, target: String): String =
        listOf(account.orEmpty(), instance.orEmpty().trimEnd('/'), type, target).joinToString("|")

    @JvmStatic
    fun load(context: Context, key: String): String? = load(preferences(context), key, System.currentTimeMillis())

    @JvmStatic
    fun save(context: Context, key: String, content: String) = save(preferences(context), key, content, System.currentTimeMillis())

    @JvmStatic
    fun delete(context: Context, key: String) {
        preferences(context).edit().remove(key).apply()
    }

    internal fun load(preferences: SharedPreferences, key: String, now: Long): String? {
        val stored = preferences.getString(key, null) ?: return null
        val draft = runCatching { JSONObject(stored) }.getOrNull() ?: return null
        if (now - draft.optLong("time") > MAX_AGE_MS) return null
        return draft.optString("content").takeIf(String::isNotEmpty)
    }

    internal fun save(preferences: SharedPreferences, key: String, content: String, now: Long) {
        val editor = preferences.edit()
        for ((other, value) in preferences.all) {
            val time = runCatching { JSONObject(value as String).optLong("time") }.getOrDefault(0L)
            if (now - time > MAX_AGE_MS) editor.remove(other)
        }
        if (content.isBlank()) editor.remove(key)
        else editor.putString(key, JSONObject().put("content", content).put("time", now).toString())
        editor.apply()
    }

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)
}
