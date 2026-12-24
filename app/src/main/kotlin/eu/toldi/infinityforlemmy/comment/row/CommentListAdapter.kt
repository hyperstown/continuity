package eu.toldi.infinityforlemmy.comment.row

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.adapters.ListingAdapter
import eu.toldi.infinityforlemmy.comment.Comment

/** A place in a list of comments. What it shows can change, for example when the user votes. */
class ListedComment(var comment: Comment)

/** Comments outside their posts. */
class CommentListAdapter(val rows: CommentRows, retryLoadingMore: Runnable) : ListingAdapter<ListedComment, CommentRow>(
    COMPARISON, rows.activity, rows.activity.customThemeWrapper, R.string.load_comments_failed, retryLoadingMore) {

    override fun createItem(inflater: LayoutInflater, parent: ViewGroup) = CommentRow(rows, parent)

    override fun bindItem(row: CommentRow, item: ListedComment) = row.bind(item.comment)

    private fun findPosition(id: Int) = currentList?.indexOfFirst { it?.comment?.id == id } ?: -1

    /** The comment as it is now, or null if the list does not have it. */
    fun find(id: Int): Comment? = findPosition(id).takeIf { it >= 0 }?.let { currentList!![it]!!.comment }

    /** Shows the new state of a comment if the list has it. */
    fun show(comment: Comment) {
        val position = findPosition(comment.id)
        if (position >= 0) {
            currentList!![position]!!.comment = comment
            notifyItemChanged(position, CHANGE)
        }
    }

    private companion object {
        /** Marks a change of a comment, so that its row stays. */
        val CHANGE = Any()

        val COMPARISON = object : DiffUtil.ItemCallback<ListedComment>() {
            override fun areItemsTheSame(old: ListedComment, new: ListedComment) = old.comment.id == new.comment.id

            override fun areContentsTheSame(old: ListedComment, new: ListedComment) = old.comment == new.comment
        }
    }
}
