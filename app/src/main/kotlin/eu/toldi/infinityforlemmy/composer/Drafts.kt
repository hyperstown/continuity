package eu.toldi.infinityforlemmy.composer

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** @property author the full name of the account that was going to send it, or "" if that is the one that is signed in */
data class Draft(val content: String, val author: String)

/** What was written but not sent, per account and instance, so that a composer can offer it again for 30 days. */
object Drafts {
    // The name is older than drafts of posts.
    const val PREFERENCES_FILE = "continuity_comment_drafts"
    const val REPLY = "reply"
    const val EDIT = "edit"
    const val POST = "post"
    const val MESSAGE = "message"
    private const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000

    /** @param target what is written, such as "comment:5" for a reply to that comment or a change of it */
    @JvmStatic
    fun key(account: String?, instance: String?, type: String, target: String): String =
        listOf(account.orEmpty(), instance.orEmpty().trimEnd('/'), type, target).joinToString("|")

    @JvmStatic
    fun load(context: Context, key: String): Draft? = load(preferences(context), key, System.currentTimeMillis())

    /** Without any content, this deletes the draft. */
    @JvmStatic
    @JvmOverloads
    fun save(context: Context, key: String, content: String, author: String = "") =
        save(preferences(context), key, Draft(content, author), System.currentTimeMillis())

    @JvmStatic
    fun delete(context: Context, key: String) {
        preferences(context).edit().remove(key).apply()
    }

    fun load(preferences: SharedPreferences, key: String, now: Long): Draft? {
        val stored = preferences.getString(key, null) ?: return null
        val draft = runCatching { JSONObject(stored) }.getOrNull() ?: return null
        if (now - draft.optLong("time") > MAX_AGE_MS) return null
        return Draft(draft.optString("content"), draft.optString("author")).takeIf { it.content.isNotEmpty() }
    }

    fun save(preferences: SharedPreferences, key: String, draft: Draft, now: Long) {
        val editor = preferences.edit()
        for ((other, value) in preferences.all) {
            val time = runCatching { JSONObject(value as String).optLong("time") }.getOrDefault(0L)
            if (now - time > MAX_AGE_MS) editor.remove(other)
        }
        if (draft.content.isBlank()) editor.remove(key)
        else editor.putString(key, JSONObject().put("content", draft.content).put("author", draft.author).put("time", now).toString())
        editor.apply()
    }

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)
}
