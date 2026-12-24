package eu.toldi.infinityforlemmy.comment.row

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Loading
import eu.toldi.infinityforlemmy.databinding.ItemDiscussionNoticeBinding

/** A line of a discussion that is no comment itself. */
class NoticeRow private constructor(
    private val rows: CommentRows, private val views: ItemDiscussionNoticeBinding, private val listener: DiscussionAdapter.Listener,
) : RecyclerView.ViewHolder(views.root) {

    constructor(rows: CommentRows, parent: ViewGroup, listener: DiscussionAdapter.Listener) :
            this(rows, ItemDiscussionNoticeBinding.inflate(LayoutInflater.from(parent.context), parent, false), listener)

    private val activity = rows.activity
    private var line: DiscussionLine = DiscussionLine.Wait

    init {
        val theme = activity.customThemeWrapper
        itemView.setBackgroundColor(theme.commentBackgroundColor)
        views.noticeProgress.setIndicatorColor(theme.colorAccent)
        rows.applyLook(views.noticeText, theme.colorAccent)
        rows.applyLook(views.noticeAllComments, theme.colorAccent)
        views.noticeAllComments.setOnClickListener { listener.showAll() }
    }

    fun bind(line: DiscussionLine) {
        this.line = line
        val depth = when (line) {
            is DiscussionLine.More -> line.depth
            is DiscussionLine.Continuation -> line.depth
            else -> 0
        }
        views.commentLines.show(depth, rows.lineColors, rows.settings.oneLine)

        val isLoading = isBusy(line)
        views.noticeProgress.isVisible = isLoading
        views.noticeText.text = if (isLoading) activity.getString(R.string.loading) else describe(line)
        // Without anything above the thread, there is only one way.
        val leadsToAll = line is DiscussionLine.Thread && !line.hasParents
        views.noticeAllComments.isVisible = line is DiscussionLine.Thread && line.hasParents
        if (isLoading) {
            views.noticeText.setOnClickListener(null)
            views.noticeText.isClickable = false
        } else {
            views.noticeText.setOnClickListener { if (leadsToAll) listener.showAll() else listener.open(line) }
        }
    }

    private fun isBusy(line: DiscussionLine) = when (line) {
        is DiscussionLine.More -> line.loading == Loading.NOW
        is DiscussionLine.Thread -> line.loading == Loading.NOW
        // Nobody has to ask for these.
        is DiscussionLine.Rest -> line.loading != Loading.FAILED
        else -> line is DiscussionLine.Wait
    }

    private fun describe(line: DiscussionLine): String = when (line) {
        is DiscussionLine.More ->
            if (line.loading == Loading.FAILED) activity.getString(R.string.comment_load_more_comments_failed)
            else activity.resources.getQuantityString(R.plurals.more_replies, line.count, line.count)
        is DiscussionLine.Continuation -> activity.getString(R.string.comment_continue_thread)
        is DiscussionLine.Thread -> activity.getString(when {
            line.loading == Loading.FAILED -> R.string.comment_load_more_comments_failed
            line.hasParents -> R.string.show_parent_comments
            else -> R.string.view_all_comments_short
        })
        is DiscussionLine.Rest -> activity.getString(R.string.comment_load_more_comments_failed)
        is DiscussionLine.Failed -> activity.getString(R.string.load_comments_failed) + "\n" + line.failure.describe(activity)
        is DiscussionLine.None -> activity.getString(if (line.isThread) R.string.comment_unavailable else R.string.no_comments_yet)
        is DiscussionLine.Shown, DiscussionLine.Wait -> ""
    }
}
