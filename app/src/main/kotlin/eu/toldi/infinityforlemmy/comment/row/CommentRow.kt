package eu.toldi.infinityforlemmy.comment.row

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import com.google.android.material.button.MaterialButton
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Fold
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Mark
import eu.toldi.infinityforlemmy.customviews.SwipeAction
import eu.toldi.infinityforlemmy.customviews.VoteButtons
import eu.toldi.infinityforlemmy.databinding.ItemCommentBinding
import eu.toldi.infinityforlemmy.markdown.TitleMarkdown
import eu.toldi.infinityforlemmy.utils.Utils

/** A comment in a discussion, or in a list of comments from several of them. */
class CommentRow private constructor(private val rows: CommentRows, private val views: ItemCommentBinding) :
    RecyclerView.ViewHolder(views.root) {

    constructor(rows: CommentRows, parent: ViewGroup) :
            this(rows, ItemCommentBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    /** What the row shows now. */
    var comment: Comment? = null
        private set

    private val activity = rows.activity
    private val settings = rows.settings
    private val isInDiscussion = rows.place == CommentRows.Place.DISCUSSION
    private val theme = activity.customThemeWrapper
    private val votes = VoteButtons(views.commentUpvote, views.commentScore, views.commentDownvote, views.commentDownvotes, rows.votes, ::vote)
    private val links = if (settings.repeatsLinks) CommentLinks(rows, views.commentLinks) else null

    init {
        rows.applyLook(views.commentReason, theme.secondaryTextColor)
        rows.applyLook(views.commentCommunity, theme.subreddit)
        rows.applyLook(views.commentAuthor, theme.username)
        rows.applyLook(views.commentInfo, theme.secondaryTextColor)
        rows.applyLook(views.commentPost, theme.primaryTextColor, activity.titleTypeface)
        for (text in listOf(views.commentScore, views.commentDownvotes, views.commentFold)) {
            rows.applyLook(text, theme.commentIconAndInfoColor)
        }
        for (button in listOf(views.commentMore, views.commentFold, views.commentSave, views.commentReply)) {
            button.iconTint = ColorStateList.valueOf(theme.commentIconAndInfoColor)
        }
        views.commentPin.setColorFilter(theme.moderator)
        views.commentDivider.setBackgroundColor(theme.dividerColor)
        views.commentDivider.isVisible = settings.dividers && isInDiscussion
        views.commentIcon.isVisible = settings.hasAvatars && isInDiscussion
        views.commentCommunity.isVisible = !isInDiscussion
        views.commentAuthor.isVisible = rows.place != CommentRows.Place.PERSON
        views.commentPost.isVisible = !isInDiscussion
        if (settings.voteButtonsOnTheRight) {
            val buttons = views.commentButtons
            val space = views.commentButtonsSpace
            buttons.removeAllViews()
            listOf(views.commentReply, views.commentSave, views.commentFold, views.commentMore, space, views.commentUpvote,
                views.commentScore, views.commentDownvote, views.commentDownvotes).forEach(buttons::addView)
        }

        views.commentCommunity.onTap { rows.activity.startActivity(ViewSubredditDetailActivity.intent(activity, it.community)) }
        for (view in listOf(views.commentAuthor, views.commentIcon)) {
            view.onTap { activity.startActivity(ViewUserDetailActivity.intent(activity, it.author.qualifiedName)) }
        }
        views.commentInfo.setOnClickListener {
            val edited = comment?.edited ?: 0
            if (edited > 0) {
                Toast.makeText(activity, activity.getString(R.string.edited_time, rows.times.write(edited)), Toast.LENGTH_SHORT).show()
            } else {
                itemView.performClick()
            }
        }
        views.commentMore.onTap(rows.listener::openMenu)
        views.commentFold.onTap(rows.listener::toggle)
        views.commentSave.onTap { rows.actions.setSaved(it, !it.isSaved) }
        views.commentReply.onTap(rows.actions::reply)
        when {
            !isInDiscussion -> {
                itemView.onTap(rows.listener::open)
                itemView.onLongPress(rows.listener::openMenu)
            }
            settings.swapTaps -> {
                itemView.onTap(::toggle)
                itemView.onLongPress(::switchButtons)
            }
            else -> {
                itemView.onTap(::switchButtons)
                itemView.onLongPress(::toggle)
            }
        }
    }

    private fun View.onTap(action: (Comment) -> Unit) = setOnClickListener { comment?.let(action) }

    private fun View.onLongPress(action: (Comment) -> Unit) = setOnLongClickListener {
        comment?.let(action)
        true
    }

    /**
     * @param reason says why the comment is in the list, or 0
     * @param isUnread in the inbox, whether the user has not read it yet
     */
    fun bind(comment: Comment, @StringRes reason: Int = 0, isUnread: Boolean = false) {
        views.commentReason.isVisible = reason != 0
        if (reason != 0) {
            val text = activity.getString(reason)
            views.commentReason.text = text
            views.commentReason.contentDescription = if (isUnread) activity.getString(R.string.inbox_unread, text) else null
        }
        bind(DiscussionLine.Shown(comment, 0, Fold.OPEN, if (isUnread) Mark.UNREAD else Mark.NONE))
    }

    fun bind(line: DiscussionLine.Shown) {
        val comment = line.comment
        this.comment = comment
        itemView.setBackgroundColor(rows.getBackground(line.mark))
        itemView.updateGap(rows, line.depth)
        views.commentLines.show(line.depth, rows.lineColors, settings.oneLine)

        if (isInDiscussion) {
            if (settings.hasAvatars) {
                Utils.showIcon(views.commentIcon, comment.author.avatar)
            }
        } else {
            rows.names.writeCommunity(views.commentCommunity, comment.community.substringBefore('@'), comment.community)
            views.commentPost.text = TitleMarkdown.read(comment.postTitle, itemView.context)
        }
        rows.writeAuthor(views.commentAuthor, comment)
        views.commentPin.isVisible = comment.isDistinguished

        rows.markdown.show(views.commentText, describe(comment), comment.isPostNsfw)
        // Links still work, but a tap next to them belongs to the whole row.
        views.commentText.isClickable = false
        views.commentText.isLongClickable = false
        links?.show(rows.markdown.getLinks(views.commentText), views.commentText)

        votes.bind(comment.vote, comment.upvotes, comment.downvotes)
        views.commentSave.show(if (comment.isSaved) R.drawable.ic_bookmark_grey_24dp else R.drawable.ic_bookmark_border_grey_24dp,
            if (comment.isSaved) R.string.unsave_comment else R.string.save_comment)
        views.commentReply.isVisible = !comment.isGone
        views.commentReply.iconTint = ColorStateList.valueOf(
            if (rows.actions.canReply(comment)) theme.commentIconAndInfoColor else theme.voteAndReplyUnavailableButtonColor)
        val isOpen = line.fold == Fold.OPEN
        views.commentFold.isVisible = isInDiscussion && comment.replies > 0
        views.commentFold.show(if (isOpen) R.drawable.ic_expand_less_grey_24dp else R.drawable.ic_expand_more_grey_24dp,
            if (isOpen) R.string.fold_replies else R.string.unfold_replies)
        val hasNumber = !isOpen || settings.alwaysCountReplies
        views.commentFold.text = if (hasNumber) "+${comment.replies}" else null
        // The menu has the first and the last of them, and the replies can be folded with a long tap, too.
        views.commentButtons.optional =
            if (hasNumber) listOf(views.commentSave, views.commentReply) else listOf(views.commentSave, views.commentFold, views.commentReply)
        showButtons(comment)
    }

    private fun MaterialButton.show(icon: Int, title: Int) {
        setIconResource(icon)
        contentDescription = context.getString(title)
    }

    private fun describe(comment: Comment): String {
        val state = when {
            comment.isRemoved -> R.string.removed_by_moderator
            comment.isDeleted -> R.string.deleted_by_creator
            else -> return comment.text
        }
        // Some still get the text: moderators and administrators.
        return "*${activity.getString(state)}*\n\n${comment.text}".trim()
    }

    private fun showButtons(comment: Comment) {
        // In a list, a tap opens the comment, so nothing could bring them back.
        val isShown = !isInDiscussion || settings.buttonsHidden == comment.id in rows.switched
        views.commentButtons.isVisible = isShown
        views.commentInfo.text = rows.describe(comment, hasScore = !isShown)
    }

    private fun vote(vote: Int) {
        comment?.let { rows.actions.vote(it, vote) }
    }

    private fun toggle(comment: Comment) {
        if (comment.replies > 0 || settings.foldCompletely) {
            rows.listener.toggle(comment)
        }
    }

    private fun switchButtons(comment: Comment) {
        if (!settings.tapHidesButtons) {
            return
        }
        if (!rows.switched.remove(comment.id)) {
            rows.switched.add(comment.id)
        }
        (itemView.parent as? ViewGroup)?.let { TransitionManager.beginDelayedTransition(it, AutoTransition()) }
        showButtons(comment)
    }

    fun runSwipeAction(action: SwipeAction) {
        val comment = comment ?: return
        when (action) {
            SwipeAction.UPVOTE -> vote(1)
            SwipeAction.DOWNVOTE -> if (!settings.hideDownvotes) vote(-1)
            SwipeAction.REPLY -> if (!comment.isGone) rows.actions.reply(comment)
            SwipeAction.SAVE -> rows.actions.setSaved(comment, !comment.isSaved)
            SwipeAction.SHARE -> rows.actions.share(comment)
            SwipeAction.HIDE -> if (isInDiscussion) toggle(comment) else rows.listener.toggle(comment)
            SwipeAction.FOLD_THREAD -> rows.listener.foldThread(comment)
            SwipeAction.NONE -> Unit
        }
    }
}

/** Leaves room before a thread, if the user wants that. */
internal fun View.updateGap(rows: CommentRows, depth: Int) {
    val margins = layoutParams as ViewGroup.MarginLayoutParams
    margins.topMargin = if (rows.settings.gaps && rows.place == CommentRows.Place.DISCUSSION && depth == 0) rows.pixels(16) else 0
    layoutParams = margins
}
