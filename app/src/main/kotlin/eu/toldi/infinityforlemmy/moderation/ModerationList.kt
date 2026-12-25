package eu.toldi.infinityforlemmy.moderation

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import eu.toldi.infinityforlemmy.R

/**
 * What moderators and administrators can read about their work.
 *
 * @property reports what the reports in it are about, as in the paths of Lemmy's API, or null if there are none in it
 */
enum class ModerationList(@StringRes val title: Int, @StringRes val emptyText: Int, val reports: String? = null) {
    POST_REPORTS(R.string.moderation_posts, R.string.moderation_no_reports, "post"),
    COMMENT_REPORTS(R.string.moderation_comments, R.string.moderation_no_reports, "comment"),
    MESSAGE_REPORTS(R.string.moderation_messages, R.string.moderation_no_reports, "private_message"),
    APPLICATIONS(R.string.moderation_applications, R.string.moderation_no_applications),
    BANNED(R.string.moderation_banned, R.string.moderation_nobody_banned),
    LOG(R.string.moderation_log, R.string.moderation_empty),
    VOTES(R.string.moderation_votes, R.string.mod_no_votes);

    /** Whether somebody has to decide on what is in it. */
    val hasCases get() = reports != null || this == APPLICATIONS

    /** How much of it nobody has decided on yet. */
    fun count(cases: OpenCases) = when (this) {
        POST_REPORTS -> cases.posts
        COMMENT_REPORTS -> cases.comments
        MESSAGE_REPORTS -> cases.messages
        APPLICATIONS -> cases.applications
        else -> 0
    }

    companion object {
        /**
         * The lists about a community, or about the whole instance.
         *
         * @param isModerator whether the user moderates it, or any community of the instance. Administrators do.
         * @param isWhole whether it is about the whole instance
         */
        @JvmStatic
        fun listFor(isModerator: Boolean, isAdmin: Boolean, isWhole: Boolean) = when {
            isAdmin && isWhole -> listOf(POST_REPORTS, COMMENT_REPORTS, MESSAGE_REPORTS, APPLICATIONS, BANNED, LOG)
            isModerator -> listOf(POST_REPORTS, COMMENT_REPORTS, LOG)
            else -> listOf(LOG)
        }
    }
}

/** What the lists of a screen leave out. It lives on when the screen turns. */
class ModerationFilter : ViewModel() {
    /** Whether the lists also have what somebody has decided on. */
    var hasDecided = false

    /** What the log tells about, or null for everything. */
    var action: LogAction? = null
}
