package eu.toldi.infinityforlemmy.comment.row

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.CommentActions
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.customviews.VoteButtons
import eu.toldi.infinityforlemmy.markdown.RowMarkdown
import eu.toldi.infinityforlemmy.user.NameWriter
import eu.toldi.infinityforlemmy.user.Role
import eu.toldi.infinityforlemmy.utils.TimeWriter
import eu.toldi.infinityforlemmy.utils.Utils

/**
 * What the rows for comments share.
 *
 * @property switched the ids of the comments whose buttons the user has hidden or brought back
 */
class CommentRows(
    internal val activity: BaseActivity,
    glide: RequestManager,
    internal val actions: CommentActions,
    internal val place: Place,
    val settings: CommentSettings,
    internal val switched: MutableSet<Int>,
    internal val listener: Listener,
) {
    enum class Place {
        /** Below the post, among the comments that they answer. */
        DISCUSSION,
        /** A list of comments from several discussions. */
        LIST,
        /** The comments of one person, whom the rows do not have to name. */
        PERSON,
    }

    /** What happens after a tap depends on the screen. */
    interface Listener {
        /** Shows the comment in its discussion. */
        fun open(comment: Comment)

        /** Everything that can be done with the comment. */
        fun openMenu(comment: Comment)

        /** Folds the comment, or unfolds it. */
        fun toggle(comment: Comment)

        /** Folds the whole thread that the comment is in. */
        fun foldThread(comment: Comment) = Unit
    }

    private val theme = activity.customThemeWrapper
    internal val names = NameWriter(activity, settings.displayNames, settings.hideInstances, settings.marksNewAccounts)
    internal val markdown = RowMarkdown(activity, glide, theme.commentColor, settings.picturesAsLinks)
    internal val times = TimeWriter(activity, settings.elapsedTime, settings.timeFormat)
    internal val votes = VoteButtons.Look(
        plain = theme.commentIconAndInfoColor,
        upvoted = theme.upvoted,
        downvoted = theme.downvoted,
        hasDownvotes = !settings.hideDownvotes,
        isCounted = !settings.hideVotes,
        isExact = settings.absoluteVotes,
        isSeparate = settings.separateVotes,
    )
    /** Of the lines that show how deep a comment is. */
    internal val lineColors = intArrayOf(theme.commentVerticalBarColor1, theme.commentVerticalBarColor2, theme.commentVerticalBarColor3,
        theme.commentVerticalBarColor4, theme.commentVerticalBarColor5, theme.commentVerticalBarColor6, theme.commentVerticalBarColor7)

    internal fun pixels(dp: Int) = (dp * activity.resources.displayMetrics.density).toInt()

    internal fun applyLook(view: TextView, color: Int, typeface: Typeface? = activity.typeface) {
        view.setTextColor(color)
        typeface?.let(view::setTypeface)
    }

    internal fun getBackground(mark: DiscussionLine.Mark): Int = when (mark) {
        DiscussionLine.Mark.NONE -> theme.commentBackgroundColor
        DiscussionLine.Mark.NEW -> ColorUtils.blendARGB(theme.commentBackgroundColor, theme.colorAccent, 0.15f)
        DiscussionLine.Mark.OPENED -> theme.singleCommentThreadBackgroundColor
        DiscussionLine.Mark.FOUND -> ColorUtils.blendARGB(theme.commentBackgroundColor, theme.colorAccent, 0.4f)
        DiscussionLine.Mark.UNREAD -> theme.unreadMessageBackgroundColor
    }

    internal fun writeAuthor(view: TextView, comment: Comment) {
        val roles = listOfNotNull(
            Role.POST_AUTHOR.takeIf { comment.isByPostAuthor },
            Role.ADMIN.takeIf { comment.isByAdmin },
            Role.MODERATOR.takeIf { comment.isByModerator },
            Role.SELF.takeIf { actions.isOwn(comment) },
        )
        names.writeAuthor(view, comment.author, roles, comment.isByBot, comment.isAuthorBanned)
    }

    /** @param hasScore whether to say how others voted, unless the user does not want to know */
    internal fun describe(comment: Comment, hasScore: Boolean): CharSequence {
        val text = SpannableStringBuilder()
        if (hasScore && !settings.hideVotes) {
            text.append(activity.getString(R.string.top_score, Utils.getNVotes(settings.absoluteVotes, comment.score)))
            if (comment.vote != 0) {
                val color = if (comment.vote > 0) votes.upvoted else votes.downvoted
                text.setSpan(ForegroundColorSpan(color), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            text.append(" · ")
        }
        val written = times.write(comment.published)
        return text.append(if (comment.edited > 0) activity.getString(R.string.time_and_edited, written) else written)
    }
}
