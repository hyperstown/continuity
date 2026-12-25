package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import androidx.fragment.app.Fragment
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.PostActions

/** Everything that the user can do with a post in a list. */
class PostMenuBottomSheetFragment : OptionsBottomSheetFragment() {
    /** The list that the post is in. */
    interface Host {
        val postActions: PostActions
    }

    companion object {
        private const val POST = "post"

        /** @param list has to be a [Host] */
        @JvmStatic
        fun show(list: Fragment, post: Post) {
            PostMenuBottomSheetFragment().apply {
                arguments = Bundle().apply { putParcelable(POST, post) }
            }.show(list.childFragmentManager, null)
        }
    }

    override fun addOptions() {
        @Suppress("DEPRECATION")
        val post: Post = requireArguments().getParcelable(POST)!!
        val actions = (requireParentFragment() as Host).postActions
        val isOwn = actions.isOwn(post)

        // Without an account, only what the device can do by itself.
        if (actions.isSignedIn) {
            val isUpvoted = post.voteType > 0
            addOption(if (isUpvoted) R.drawable.ic_upvote_filled_24dp else R.drawable.ic_upvote_24dp,
                if (isUpvoted) R.string.undo_upvote else R.string.upvote) { actions.vote(post, 1) }
            if (actions.canDownvote()) {
                val isDownvoted = post.voteType < 0
                addOption(if (isDownvoted) R.drawable.ic_downvote_filled_24dp else R.drawable.ic_downvote_24dp,
                    if (isDownvoted) R.string.undo_downvote else R.string.downvote) { actions.vote(post, -1) }
            }
            addOption(if (post.isSaved) R.drawable.ic_bookmark_24dp else R.drawable.ic_bookmark_border_24dp,
                if (post.isSaved) R.string.action_unsave_post else R.string.action_save_post) { actions.setSaved(post, !post.isSaved) }
        }
        if (actions.isSignedIn) {
            addOption(R.drawable.ic_comment_black_24, R.string.settings_category_comment_title) { actions.comment(post) }
        }
        addOption(R.drawable.ic_share_24dp, R.string.action_share) { actions.share(post) }
        addOption(R.drawable.ic_image_24dp, R.string.share_as_image) { ShareImageBottomSheetFragment.show(requireParentFragment(), post) }
        addOption(R.drawable.ic_hide_read_posts_24dp, if (post.isHidden) R.string.action_unhide_post else R.string.action_hide_post) {
            actions.setHidden(post, !post.isHidden)
        }
        if (actions.isSignedIn) {
            addOption(R.drawable.ic_check_circle_toolbar_24dp, if (post.isRead) R.string.action_mark_unread else R.string.action_mark_read) {
                actions.setRead(post, !post.isRead)
            }
            addOption(R.drawable.ic_reply_24dp, R.string.action_crosspost) { actions.crosspost(post) }
            if (isOwn) {
                addOption(R.drawable.ic_edit_24dp, R.string.action_edit_post) { actions.edit(post) }
                addOption(if (post.isMarkedAsNSFW) R.drawable.ic_nsfw_off_24dp else R.drawable.ic_nsfw_on_24dp,
                    if (post.isMarkedAsNSFW) R.string.action_unmark_nsfw else R.string.action_mark_nsfw) {
                    actions.setNsfw(post, !post.isMarkedAsNSFW)
                }
                if (post.isDeleted) {
                    addOption(R.drawable.ic_undo_24dp, R.string.restore) { actions.restore(post) }
                } else {
                    addOption(R.drawable.ic_delete_24dp, R.string.action_delete_post) { actions.delete(post) }
                }
            }
        }
        if (!post.selfText.isNullOrEmpty()) {
            addOption(R.drawable.ic_copy_24dp, R.string.copy_text) { actions.copyText(post) }
        }
        addOption(R.drawable.ic_subreddit_24dp, post.subredditNamePrefixed) {
            startActivity(ViewSubredditDetailActivity.intent(requireContext(), post.subredditNamePrefixed))
        }
        addOption(R.drawable.ic_account_circle_24dp, post.authorNamePrefixed) {
            startActivity(ViewUserDetailActivity.intent(requireContext(), post.authorNamePrefixed))
        }
        addOption(R.drawable.ic_filter_24dp, R.string.action_add_to_post_filter) { actions.addToFilter(post) }
        if (actions.isSignedIn) {
            if (!isOwn) {
                addOption(R.drawable.ic_report_24dp, R.string.action_report) { actions.report(post) }
                addOption(R.drawable.ic_block_24dp, R.string.block_user) { actions.blockAuthor(post) }
            }
            addOption(R.drawable.ic_block_24dp, R.string.block_community) { actions.blockCommunity(post) }
        }
        if (actions.canModerate(post)) {
            addOption(R.drawable.ic_verified_user_24dp, R.string.moderation) { ModeratorBottomSheetFragment.show(requireParentFragment(), post) }
        }
    }
}
