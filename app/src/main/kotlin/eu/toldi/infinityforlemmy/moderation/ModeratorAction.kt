package eu.toldi.infinityforlemmy.moderation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R

/**
 * What moderators and administrators can do with a post or a comment and with who wrote it. All but purging can be undone.
 *
 * @property isForAdmins whether only the administrators of the instance can do it
 */
enum class ModeratorAction(
    @DrawableRes val icon: Int,
    @StringRes private val title: Int,
    @StringRes private val undoTitle: Int,
    val isForAdmins: Boolean = false,
) {
    REMOVE(R.drawable.ic_delete_24dp, R.string.mod_remove, R.string.mod_restore),
    LOCK(R.drawable.ic_outline_lock_24dp, R.string.mod_lock, R.string.mod_unlock),
    PIN(R.drawable.ic_thumbtack_24dp, R.string.mod_feature, R.string.mod_unfeature),
    PIN_ON_INSTANCE(R.drawable.ic_thumbtack_24dp, R.string.admin_feature_local, R.string.admin_unfeature_local, true),
    DISTINGUISH(R.drawable.ic_verified_user_24dp, R.string.mod_distinguish, R.string.mod_undistinguish),
    BAN(R.drawable.ic_block_24dp, R.string.mod_ban, R.string.mod_unban),
    BAN_FROM_INSTANCE(R.drawable.ic_block_24dp, R.string.admin_ban, R.string.admin_unban, true),
    APPOINT(R.drawable.ic_groups_24, R.string.mod_appoint, R.string.community_editor_remove_moderator),
    PURGE(R.drawable.ic_delete_all_24, R.string.admin_purge, R.string.admin_purge, true);

    /** @param isDone whether it has been done, so that it can only be undone */
    @StringRes
    fun getTitle(isDone: Boolean) = if (isDone) undoTitle else title
}

/**
 * What a moderator has decided on.
 *
 * @property reason for everybody to read in the log, or ""
 * @property days how long a ban lasts, or null for one without an end
 * @property isWithContent whether a ban also removes everything that the person has written
 */
class Decision @JvmOverloads constructor(reason: String = "", val days: Int? = null, val isWithContent: Boolean = false) {
    val reason = reason.trim()
}

/** @property path without the part that all paths of the API start with */
data class ModerationRequest(val path: String, val form: Map<String, Any>)

/** Writes the requests about people, which do not depend on what they have written. */
object PersonRequests {
    private const val DAY_SECONDS = 86_400L

    /** @param now in milliseconds */
    internal fun writeBan(person: Int, isBan: Boolean, decision: Decision, now: Long): Map<String, Any> = buildMap {
        put("person_id", person)
        put("ban", isBan)
        put("remove_data", isBan && decision.isWithContent)
        if (isBan && decision.days != null && decision.days > 0) {
            put("expires", now / 1000 + decision.days * DAY_SECONDS)
        }
        putAll(writeReason(decision))
    }

    internal fun writeReason(decision: Decision) = if (decision.reason.isEmpty()) emptyMap() else mapOf("reason" to decision.reason)

    @JvmStatic
    fun ban(person: Int, isBan: Boolean, decision: Decision, now: Long) = ModerationRequest("user/ban", writeBan(person, isBan, decision, now))

    @JvmStatic
    fun makeAdmin(person: Int, isAdmin: Boolean) = ModerationRequest("admin/add", mapOf("person_id" to person, "added" to isAdmin))

    @JvmStatic
    fun purge(person: Int, decision: Decision) =
        ModerationRequest("admin/purge/person", mapOf<String, Any>("person_id" to person) + writeReason(decision))
}
