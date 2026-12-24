package eu.toldi.infinityforlemmy.comment.row

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.databinding.ItemCommentFoldedBinding
import eu.toldi.infinityforlemmy.utils.Utils

/** The one line that is left of a comment that the user has folded. A tap unfolds it. */
class FoldedCommentRow private constructor(private val rows: CommentRows, private val views: ItemCommentFoldedBinding) :
    RecyclerView.ViewHolder(views.root) {

    constructor(rows: CommentRows, parent: ViewGroup) :
            this(rows, ItemCommentFoldedBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    private var comment: Comment? = null

    init {
        val theme = rows.activity.customThemeWrapper
        itemView.setBackgroundColor(theme.fullyCollapsedCommentBackgroundColor)
        rows.applyLook(views.commentAuthor, theme.username)
        rows.applyLook(views.commentReplies, theme.secondaryTextColor)
        rows.applyLook(views.commentInfo, theme.secondaryTextColor)
        views.commentIcon.isVisible = rows.settings.hasAvatars
        itemView.setOnClickListener { comment?.let(rows.listener::toggle) }
        itemView.setOnLongClickListener { itemView.performClick() }
    }

    fun bind(line: DiscussionLine.Shown) {
        val comment = line.comment
        this.comment = comment
        itemView.updateGap(rows, line.depth)
        views.commentLines.show(line.depth, rows.lineColors, rows.settings.oneLine)
        if (rows.settings.hasAvatars) {
            Utils.showIcon(views.commentIcon, comment.author.avatar)
        }
        rows.writeAuthor(views.commentAuthor, comment)
        views.commentReplies.isVisible = comment.replies > 0
        views.commentReplies.text = "+${comment.replies}"
        views.commentInfo.text = rows.describe(comment, hasScore = true)
    }
}
