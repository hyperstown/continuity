package eu.toldi.infinityforlemmy.comment.row

import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Fold
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Loading

/** The comments on a post, and the lines between them. */
class DiscussionAdapter(private val rows: CommentRows, private val listener: Listener) :
    ListAdapter<DiscussionLine, RecyclerView.ViewHolder>(COMPARISON) {

    interface Listener {
        /** Shows what the line stands for. */
        fun open(line: DiscussionLine)

        /** Leaves the thread for the whole discussion. */
        fun showAll()
    }

    private var list: RecyclerView? = null

    init {
        // A list that has nothing to show yet would forget where the user was.
        stateRestorationPolicy = StateRestorationPolicy.PREVENT
    }

    override fun onCurrentListChanged(previousList: List<DiscussionLine>, currentList: List<DiscussionLine>) {
        if (currentList.isNotEmpty() && DiscussionLine.Wait !in currentList) {
            stateRestorationPolicy = StateRestorationPolicy.ALLOW
        }
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        list = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        list = null
    }

    override fun getItemViewType(position: Int) = when (val line = getItem(position)) {
        is DiscussionLine.Shown -> if (line.fold == Fold.ALL && rows.settings.foldCompletely) FOLDED else COMMENT
        else -> NOTICE
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = when (viewType) {
        COMMENT -> CommentRow(rows, parent)
        FOLDED -> FoldedCommentRow(rows, parent)
        else -> NoticeRow(rows, parent, listener)
    }

    override fun onBindViewHolder(row: RecyclerView.ViewHolder, position: Int) {
        val line = getItem(position)
        when (row) {
            is CommentRow -> row.bind(line as DiscussionLine.Shown)
            is FoldedCommentRow -> row.bind(line as DiscussionLine.Shown)
            is NoticeRow -> row.bind(line)
        }
        if (line is DiscussionLine.Rest && line.loading == Loading.NOT_YET) {
            // The list must not change while it scrolls.
            list?.post { listener.open(line) }
        }
    }

    /** Where the comment is, or [RecyclerView.NO_POSITION]. */
    fun find(id: Int) = currentList.indexOfFirst { it is DiscussionLine.Shown && it.comment.id == id }

    /** Where the next comment on the post itself is, seen from a position in this list, or [RecyclerView.NO_POSITION]. */
    fun findThread(from: Int, isForward: Boolean): Int {
        fun startsThread(position: Int) = (getItem(position) as? DiscussionLine.Shown)?.depth == 0
        return (if (isForward) maxOf(from + 1, 0) until itemCount else minOf(from, itemCount) - 1 downTo 0)
            .firstOrNull(::startsThread) ?: RecyclerView.NO_POSITION
    }

    private companion object {
        const val COMMENT = 0
        const val FOLDED = 1
        const val NOTICE = 2

        /** Marks a change of a line, so that its row stays. */
        val CHANGE = Any()

        val COMPARISON = object : DiffUtil.ItemCallback<DiscussionLine>() {
            override fun areItemsTheSame(old: DiscussionLine, new: DiscussionLine) = when {
                old is DiscussionLine.Shown && new is DiscussionLine.Shown -> old.comment.id == new.comment.id
                old is DiscussionLine.More && new is DiscussionLine.More -> old.parent == new.parent
                old is DiscussionLine.Continuation && new is DiscussionLine.Continuation -> old.parent.id == new.parent.id
                else -> old.javaClass == new.javaClass
            }

            override fun areContentsTheSame(old: DiscussionLine, new: DiscussionLine) = old == new

            override fun getChangePayload(old: DiscussionLine, new: DiscussionLine) = CHANGE
        }
    }
}
