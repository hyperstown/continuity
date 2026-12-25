package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import androidx.fragment.app.Fragment
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.CommentActions
import eu.toldi.infinityforlemmy.post.PostPageModel

/** Everything that the user can do with a comment. */
class CommentMenuBottomSheetFragment : OptionsBottomSheetFragment() {
    /** The screen that shows the comment. */
    interface Host {
        val commentActions: CommentActions

        /** What the comment is a part of, or null in a list of comments from several discussions. */
        val discussion: PostPageModel?

        /** The comment as it is now, or null if the screen does not have it. */
        fun findComment(id: Int): Comment?

        /** In the inbox, whether the user can mark the comment as read, or else as unread. Null anywhere else. */
        fun isUnread(comment: Comment): Boolean? = null

        fun setRead(comment: Comment, isRead: Boolean) = Unit
    }

    companion object {
        private const val COMMENT = "comment"

        /** @param screen has to be a [Host] */
        @JvmStatic
        fun show(screen: Fragment, comment: Comment) {
            CommentMenuBottomSheetFragment().apply {
                arguments = Bundle().apply { putInt(COMMENT, comment.id) }
            }.show(screen.childFragmentManager, null)
        }
    }

    override fun addOptions() {
        val host = requireParentFragment() as Host
        val comment = host.findComment(requireArguments().getInt(COMMENT))
        if (comment == null) {
            // Android has ended the app in the meantime, and the comments are not there yet.
            dismissAllowingStateLoss()
            return
        }
        val actions = host.commentActions
        val discussion = host.discussion
        val isOwn = actions.isOwn(comment)

        host.isUnread(comment)?.let { isUnread ->
            addOption(R.drawable.ic_check_circle_toolbar_24dp, if (isUnread) R.string.action_mark_read else R.string.action_mark_unread) {
                host.setRead(comment, isUnread)
            }
        }
        // Without an account, only what the device can do by itself.
        if (actions.isSignedIn) {
            val isUpvoted = comment.vote > 0
            addOption(if (isUpvoted) R.drawable.ic_upvote_filled_24dp else R.drawable.ic_upvote_24dp,
                if (isUpvoted) R.string.undo_upvote else R.string.upvote) { actions.vote(comment, 1) }
            if (actions.canDownvote()) {
                val isDownvoted = comment.vote < 0
                addOption(if (isDownvoted) R.drawable.ic_downvote_filled_24dp else R.drawable.ic_downvote_24dp,
                    if (isDownvoted) R.string.undo_downvote else R.string.downvote) { actions.vote(comment, -1) }
            }
            addOption(if (comment.isSaved) R.drawable.ic_bookmark_24dp else R.drawable.ic_bookmark_border_24dp,
                if (comment.isSaved) R.string.unsave_comment else R.string.save_comment) { actions.setSaved(comment, !comment.isSaved) }
            if (!comment.isGone && actions.canReply(comment)) {
                addOption(R.drawable.ic_reply_24dp, R.string.reply) { actions.reply(comment) }
            }
            if (isOwn && !comment.isRemoved) {
                if (comment.isDeleted) {
                    addOption(R.drawable.ic_undo_24dp, R.string.restore) { actions.restore(comment) }
                } else {
                    addOption(R.drawable.ic_edit_24dp, R.string.edit) { actions.edit(comment) }
                    addOption(R.drawable.ic_delete_24dp, R.string.delete) { actions.delete(comment) }
                }
            }
        }
        addOption(R.drawable.ic_share_24dp, R.string.share) { actions.share(comment) }
        discussion?.post?.value?.let { post ->
            addOption(R.drawable.ic_image_24dp, R.string.share_as_image) { ShareImageBottomSheetFragment.show(requireParentFragment(), post, comment) }
        }
        addOption(R.drawable.ic_link, R.string.copy_link) { actions.copyLink(comment) }
        if (comment.text.isNotEmpty()) {
            addOption(R.drawable.ic_copy_24dp, R.string.copy_text) { actions.copyText(comment) }
        }
        val parent = comment.parentId
        if (parent != null) {
            addOption(R.drawable.ic_arrow_upward_black_24dp, R.string.jump_to_parent_comment) {
                if (discussion != null) discussion.openParent(comment)
                else startActivity(ViewPostDetailActivity.intent(requireContext(), comment.postId, parent))
            }
        }
        if (discussion == null) {
            addOption(R.drawable.ic_subreddit_24dp, comment.community) {
                startActivity(ViewSubredditDetailActivity.intent(requireContext(), comment.community))
            }
        } else if (discussion.isWhole && (parent != null || comment.replies > 0)) {
            addOption(R.drawable.ic_expand_less_grey_24dp, R.string.fold_thread) { discussion.foldThread(comment.id) }
        }
        addOption(R.drawable.ic_account_circle_24dp, comment.author.qualifiedName) {
            startActivity(ViewUserDetailActivity.intent(requireContext(), comment.author.qualifiedName))
        }
        addOption(R.drawable.ic_filter_24dp, R.string.add_to_comment_filter) { actions.addToFilter(comment) }
        if (actions.isSignedIn && !isOwn) {
            addOption(R.drawable.ic_report_24dp, R.string.report_comment) { actions.report(comment) }
            addOption(R.drawable.ic_block_24dp, R.string.block_user) { actions.blockAuthor(comment) }
        }
        if (actions.canModerate(comment)) {
            addOption(R.drawable.ic_verified_user_24dp, R.string.moderation) {
                ModeratorBottomSheetFragment.show(requireParentFragment(), comment)
            }
        }
    }
}
