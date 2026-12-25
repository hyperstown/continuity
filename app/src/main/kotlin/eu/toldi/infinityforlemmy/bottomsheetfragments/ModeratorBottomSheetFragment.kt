package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import androidx.fragment.app.Fragment
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.ModerationActivity
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.moderation.ModeratedContent
import eu.toldi.infinityforlemmy.moderation.ModerationList
import eu.toldi.infinityforlemmy.moderation.ModeratorAction
import eu.toldi.infinityforlemmy.post.Post

/** What moderators can do with a post or a comment and with who wrote it. */
class ModeratorBottomSheetFragment : OptionsBottomSheetFragment() {
    companion object {
        private const val POST = "post"
        private const val COMMENT = "comment"

        /** @param list has to be a [PostMenuBottomSheetFragment.Host] */
        fun show(list: Fragment, post: Post) = show(list, Bundle().apply { putParcelable(POST, post) })

        /** @param screen has to be a [CommentMenuBottomSheetFragment.Host] */
        fun show(screen: Fragment, comment: Comment) = show(screen, Bundle().apply { putInt(COMMENT, comment.id) })

        private fun show(screen: Fragment, content: Bundle) =
            ModeratorBottomSheetFragment().apply { arguments = content }.show(screen.childFragmentManager, null)
    }

    override fun addOptions() {
        @Suppress("DEPRECATION")
        val post: Post? = requireArguments().getParcelable(POST)
        if (post != null) {
            val actions = (requireParentFragment() as PostMenuBottomSheetFragment.Host).postActions
            addOptions(ModeratedContent.of(post, actions.isOwn(post)), actions.isAdmin) { actions.moderate(post, it) }
            return
        }
        val host = requireParentFragment() as CommentMenuBottomSheetFragment.Host
        val comment = host.findComment(requireArguments().getInt(COMMENT))
        if (comment == null) {
            // Android has ended the app in the meantime, and the comments are not there yet.
            dismissAllowingStateLoss()
            return
        }
        val actions = host.commentActions
        addOptions(ModeratedContent.of(comment, actions.isOwn(comment)), actions.isAdmin) { actions.moderate(comment, it) }
    }

    private fun addOptions(content: ModeratedContent, isAdmin: Boolean, moderate: (ModeratorAction) -> Unit) {
        content.getActions(isAdmin).forEach { action ->
            addOption(action.icon, action.getTitle(action in content.done)) { moderate(action) }
        }
        addOption(R.drawable.ic_upvote_24dp, R.string.mod_view_votes) {
            startActivity(ModerationActivity.forContent(requireContext(), content.kind, content.id, ModerationList.VOTES))
        }
        addOption(R.drawable.ic_history_24dp, R.string.moderation_log) {
            startActivity(ModerationActivity.forContent(requireContext(), content.kind, content.id, ModerationList.LOG))
        }
    }
}
