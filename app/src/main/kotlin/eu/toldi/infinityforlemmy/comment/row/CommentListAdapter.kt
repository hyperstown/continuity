package eu.toldi.infinityforlemmy.comment.row

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.comment.Comment

class ListedComment(override var comment: Comment) : CommentPlace

/** Comments outside their posts. */
class CommentListAdapter(rows: CommentRows, retryLoadingMore: Runnable) :
    CommentPlacesAdapter<ListedComment>(rows, COMPARISON, R.string.load_comments_failed, retryLoadingMore) {

    override fun createItem(inflater: LayoutInflater, parent: ViewGroup, type: Int) = CommentRow(rows, parent)

    override fun bindItem(row: RecyclerView.ViewHolder, item: ListedComment) = (row as CommentRow).bind(item.comment)

    private companion object {
        val COMPARISON = object : DiffUtil.ItemCallback<ListedComment>() {
            override fun areItemsTheSame(old: ListedComment, new: ListedComment) = old.comment.id == new.comment.id

            override fun areContentsTheSame(old: ListedComment, new: ListedComment) = old.comment == new.comment
        }
    }
}
