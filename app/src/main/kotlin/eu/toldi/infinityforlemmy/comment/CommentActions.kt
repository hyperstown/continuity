package eu.toldi.infinityforlemmy.comment

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.widget.Toast
import androidx.annotation.StringRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.CommentFilterPreferenceActivity
import eu.toldi.infinityforlemmy.activities.ComposeCommentActivity
import eu.toldi.infinityforlemmy.activities.ModerationActivity
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.ChangeReport
import eu.toldi.infinityforlemmy.apis.Changes
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.blocks.Block
import eu.toldi.infinityforlemmy.blocks.BlockDialog
import eu.toldi.infinityforlemmy.bottomsheetfragments.CopyTextBottomSheetFragment
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customviews.ReportDialog
import eu.toldi.infinityforlemmy.dto.CommentVoteDTO
import eu.toldi.infinityforlemmy.dto.DeleteCommentDTO
import eu.toldi.infinityforlemmy.dto.ReportCommentDTO
import eu.toldi.infinityforlemmy.dto.SaveCommentDTO
import eu.toldi.infinityforlemmy.events.CommentChangedEvent
import eu.toldi.infinityforlemmy.user.UserTags
import eu.toldi.infinityforlemmy.user.UserVoteHistory
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import retrofit2.Call
import javax.inject.Inject
import javax.inject.Named

/**
 * What the user can do with a comment, as the account that is signed in. A change shows at once on every screen, see
 * [CommentChangedEvent], and is taken back if the instance refuses it.
 */
class CommentActions(private val activity: BaseActivity) {
    companion object {
        // Shared by all screens, so that everything that happens to a comment stays in order.
        private val changes = Changes(object : Changes.Kind<Comment> {
            override fun idOf(comment: Comment) = comment.id

            override fun show(comment: Comment) = EventBus.getDefault().post(CommentChangedEvent(comment))
        })

        /** Tells every screen what the instance has just sent about a comment. */
        fun renew(comment: Comment) = changes.renew(comment)
    }

    @Inject
    @field:Named("no_oauth")
    lateinit var retrofit: RetrofitHolder

    @Inject
    @field:Named("default")
    lateinit var settings: SharedPreferences

    @Inject
    @field:Named("current_account")
    lateinit var currentAccount: SharedPreferences

    @Inject
    lateinit var database: RedditDataRoomDatabase

    @Inject
    lateinit var theme: CustomThemeWrapper

    /** The full name, null while signed out. */
    private val account: String?
    private val accessToken: String?

    init {
        (activity.application as Infinity).appComponent.inject(this)
        account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        accessToken = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
    }

    val isSignedIn get() = accessToken != null

    /** Whether the user wrote the comment. */
    fun isOwn(comment: Comment) = comment.isBy(account)

    fun canDownvote() = currentAccount.getBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, true)

    fun canModerate(comment: Comment) = SharedPreferencesUtils.isModerator(currentAccount, comment.community)

    /** Whether the instance takes answers to the comment. In a locked post, only moderators can write any. */
    fun canReply(comment: Comment) = !comment.isPostLocked || canModerate(comment)

    // Changes

    /** Casts the vote, or takes it back if it was cast before. */
    fun vote(comment: Comment, vote: Int) {
        val current = if (comment.vote == vote) 0 else vote
        val owner = if (UserVoteHistory.enabled(activity)) UserTags.owner(activity) else ""
        change(comment, { it.withVote(current) }, 0, R.string.vote_failed,
            { api, token -> api.commentLike(CommentVoteDTO(comment.id, current, token)) }) { body ->
            UserVoteHistory.record(activity, owner, "comment", comment.id, body)
        }
    }

    fun setSaved(comment: Comment, isSaved: Boolean) = change(comment, { it.copy(isSaved = isSaved) },
        if (isSaved) R.string.comment_saved_success else R.string.comment_unsaved_success,
        if (isSaved) R.string.comment_saved_failed else R.string.comment_unsaved_failed,
        { api, token -> api.commentSave(SaveCommentDTO(comment.id, isSaved, token)) })

    /** Deletes the comment once the user has confirmed it. */
    fun delete(comment: Comment) {
        MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.delete_this_comment)
            .setMessage(R.string.are_you_sure)
            .setPositiveButton(R.string.delete) { _, _ -> setDeleted(comment, true) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun restore(comment: Comment) = setDeleted(comment, false)

    private fun setDeleted(comment: Comment, isDeleted: Boolean) = change(comment, { it.copy(isDeleted = isDeleted) },
        if (isDeleted) R.string.delete_post_success else R.string.comment_restored,
        if (isDeleted) R.string.delete_post_failed else R.string.comment_restore_failed,
        { api, token -> api.commentDelete(DeleteCommentDTO(comment.id, isDeleted, token)) })

    /** @param onAnswer is called with the answer of the instance, off the main thread */
    private fun change(
        comment: Comment, effect: Changes.Effect<Comment>, @StringRes successText: Int, @StringRes failureText: Int,
        request: (LemmyAPI, String) -> Call<String>, onAnswer: (String) -> Unit = {},
    ) {
        val token = accessToken
        if (token == null) {
            askToSignIn()
            return
        }
        val call = request(getApi(), token)
        changes.make(comment, effect, { listener ->
            ApiCall.start(call, { body ->
                onAnswer(body)
                Comment.readAnswer(body)
            }, listener)
        }, ChangeReport(activity, successText, failureText))
    }

    // Everything else

    fun reply(comment: Comment) {
        if (canReply(comment)) {
            activity.startActivity(ComposeCommentActivity.reply(activity, comment))
        } else {
            Toast.makeText(activity, R.string.locked_post_reply_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    fun edit(comment: Comment) = activity.startActivity(ComposeCommentActivity.edit(activity, comment))

    fun report(comment: Comment) {
        if (accessToken == null) {
            askToSignIn()
        } else {
            ReportDialog.show(activity, theme, R.string.report_comment) { reason ->
                getApi().commentReport(ReportCommentDTO(comment.id, reason, accessToken))
            }
        }
    }

    fun blockAuthor(comment: Comment) {
        if (account == null || accessToken == null) {
            askToSignIn()
        } else {
            BlockDialog.show(activity, database, retrofit.retrofit, accessToken, Block.of(account, comment.author))
        }
    }

    private fun getLink(comment: Comment) =
        if (settings.getBoolean(SharedPreferencesUtils.SHARE_LINK_ON_LOCAL_INSTANCE, false)) "${retrofit.baseURL}/comment/${comment.id}"
        else comment.link

    fun share(comment: Comment) {
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, getLink(comment))
        try {
            activity.startActivity(Intent.createChooser(share, activity.getString(R.string.share)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.no_activity_found_for_share, Toast.LENGTH_SHORT).show()
        }
    }

    fun copyLink(comment: Comment) = activity.copyLink(getLink(comment))

    fun copyText(comment: Comment) =
        CopyTextBottomSheetFragment.show(activity.supportFragmentManager, comment.text, comment.text)

    /** Lets the user leave out everything that the author writes. */
    fun addToFilter(comment: Comment) = activity.startActivity(Intent(activity, CommentFilterPreferenceActivity::class.java)
        .putExtra(CommentFilterPreferenceActivity.EXTRA_EXCLUDE_USER, comment.author.qualifiedName))

    fun moderate(comment: Comment) = activity.startActivity(ModerationActivity.forContent(activity, "comment", comment.id, comment.link))

    private fun getApi() = retrofit.retrofit.create(LemmyAPI::class.java)

    private fun askToSignIn() = Toast.makeText(activity, R.string.login_first, Toast.LENGTH_SHORT).show()
}
