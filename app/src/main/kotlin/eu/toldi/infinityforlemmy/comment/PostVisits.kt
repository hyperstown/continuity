package eu.toldi.infinityforlemmy.comment

import android.content.Context
import android.content.SharedPreferences

/**
 * When each post was last opened, per account and instance, so comments posted since then can be highlighted.
 * Keeps the most recent [MAX_ENTRIES] posts.
 */
object PostVisits {
    const val PREFERENCES_FILE = "continuity_post_visits"
    private const val MAX_ENTRIES = 1000

    /** Records a visit at [now] and returns the time of the previous visit, or 0 if there was none. */
    @JvmStatic
    fun visit(context: Context, account: String?, instance: String?, postId: Int, now: Long): Long =
        visit(context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE), key(account, instance, postId), now)

    internal fun key(account: String?, instance: String?, postId: Int) =
        listOf(account.orEmpty(), instance.orEmpty().trimEnd('/'), postId.toString()).joinToString("|")

    internal fun visit(preferences: SharedPreferences, key: String, now: Long): Long {
        val previous = preferences.getLong(key, 0L)
        val editor = preferences.edit().putLong(key, now)
        val all = preferences.all
        if (all.size >= MAX_ENTRIES) {
            all.entries.filter { it.key != key }
                .sortedBy { (it.value as? Long) ?: 0L }
                .take(all.size - MAX_ENTRIES + 1)
                .forEach { editor.remove(it.key) }
        }
        editor.apply()
        return previous
    }
}
