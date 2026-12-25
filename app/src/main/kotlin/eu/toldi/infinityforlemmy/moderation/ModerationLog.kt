package eu.toldi.infinityforlemmy.moderation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.ListingViewModel
import eu.toldi.infinityforlemmy.apis.LoadFailure
import org.json.JSONObject
import retrofit2.Call

/**
 * What the log can tell about, in the order of the array of texts `mod_action_labels`.
 *
 * @property type what Lemmy calls it in a question for the log
 * @property list the key of its list in the answer
 * @property entry the key of what was done in an item of that list
 * @param flag the key that says whether it was done or undone, or null if it cannot be undone
 * @param isFlagInverse whether the flag is set if it was undone
 */
enum class LogAction(
    val type: String,
    val list: String,
    val entry: String,
    private val flag: String?,
    private val isFlagInverse: Boolean,
    @DrawableRes val icon: Int,
    @StringRes private val text: Int,
    @StringRes private val undoingText: Int = text,
) {
    REMOVE_POST("ModRemovePost", "removed_posts", "mod_remove_post", "removed", false, R.drawable.ic_delete_24dp,
        R.string.log_remove_post, R.string.log_restore_post),
    LOCK_POST("ModLockPost", "locked_posts", "mod_lock_post", "locked", false, R.drawable.ic_outline_lock_24dp,
        R.string.log_lock_post, R.string.log_unlock_post),
    PIN_POST("ModFeaturePost", "featured_posts", "mod_feature_post", "featured", false, R.drawable.ic_thumbtack_24dp,
        R.string.log_pin_post, R.string.log_unpin_post),
    REMOVE_COMMENT("ModRemoveComment", "removed_comments", "mod_remove_comment", "removed", false, R.drawable.ic_delete_24dp,
        R.string.log_remove_comment, R.string.log_restore_comment),
    REMOVE_COMMUNITY("ModRemoveCommunity", "removed_communities", "mod_remove_community", "removed", false, R.drawable.ic_delete_24dp,
        R.string.log_remove_community, R.string.log_restore_community),
    BAN_FROM_COMMUNITY("ModBanFromCommunity", "banned_from_community", "mod_ban_from_community", "banned", false, R.drawable.ic_block_24dp,
        R.string.log_ban_from_community, R.string.log_unban_from_community),
    APPOINT_MODERATOR("ModAddCommunity", "added_to_community", "mod_add_community", "removed", true, R.drawable.ic_groups_24,
        R.string.log_appoint_moderator, R.string.log_dismiss_moderator),
    TRANSFER_COMMUNITY("ModTransferCommunity", "transferred_to_community", "mod_transfer_community", null, false, R.drawable.ic_groups_24,
        R.string.log_transfer_community),
    APPOINT_ADMIN("ModAdd", "added", "mod_add", "removed", true, R.drawable.ic_verified_user_24dp,
        R.string.log_appoint_admin, R.string.log_dismiss_admin),
    BAN("ModBan", "banned", "mod_ban", "banned", false, R.drawable.ic_block_24dp,
        R.string.log_ban, R.string.log_unban),
    HIDE_COMMUNITY("ModHideCommunity", "hidden_communities", "mod_hide_community", "hidden", false, R.drawable.ic_hide_read_posts_24dp,
        R.string.log_hide_community, R.string.log_show_community),
    PURGE_PERSON("AdminPurgePerson", "admin_purged_persons", "admin_purge_person", null, false, R.drawable.ic_delete_all_24,
        R.string.log_purge_person),
    PURGE_COMMUNITY("AdminPurgeCommunity", "admin_purged_communities", "admin_purge_community", null, false, R.drawable.ic_delete_all_24,
        R.string.log_purge_community),
    PURGE_POST("AdminPurgePost", "admin_purged_posts", "admin_purge_post", null, false, R.drawable.ic_delete_all_24,
        R.string.log_purge_post),
    PURGE_COMMENT("AdminPurgeComment", "admin_purged_comments", "admin_purge_comment", null, false, R.drawable.ic_delete_all_24,
        R.string.log_purge_comment);

    fun isUndoing(entry: JSONObject) = flag != null && entry.getBoolean(flag) == isFlagInverse

    @StringRes
    fun getText(isUndoing: Boolean) = if (isUndoing) undoingText else text
}

/**
 * The log from the newest entry to the oldest. Lemmy hands out a list for each kind of action, all with their own pages, so an entry can be
 * shown once no list can have a newer one on its next page.
 *
 * @param request asks for a page, the first of which is 1
 */
class LogPages(private val request: (page: Int) -> Call<String>) : ListingViewModel.Pages<ModerationEntry> {
    private var nextPage = 1
    /** Entries that are older than what the next page may have. */
    private var waiting = emptyList<LogEntry>()

    override fun loadNext(listener: ApiCall.Listener<ListingViewModel.Page<ModerationEntry>>) =
        ApiCall.start(request(nextPage), ::take, object : ApiCall.Listener<ListingViewModel.Page<ModerationEntry>> {
            override fun onSuccess(page: ListingViewModel.Page<ModerationEntry>) {
                nextPage++
                listener.onSuccess(page)
            }

            override fun onFailure(failure: LoadFailure) = listener.onFailure(failure)
        })

    /** Takes the next answer, and gives what can be shown now. */
    fun take(body: String): ListingViewModel.Page<ModerationEntry> {
        val lists = LogEntry.readLists(body).filter { it.isNotEmpty() }
        // From here on, every list may have something new.
        val limit = lists.maxOfOrNull { it.last().time }
        val (shown, others) = (waiting + lists.flatten()).sortedByDescending { it.time }.partition { limit == null || it.time >= limit }
        waiting = others
        return ListingViewModel.Page(shown, lists.isEmpty())
    }
}
