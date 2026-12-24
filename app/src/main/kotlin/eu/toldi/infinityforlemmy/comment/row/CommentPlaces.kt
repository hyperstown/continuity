package eu.toldi.infinityforlemmy.comment.row

import androidx.annotation.StringRes
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.adapters.ListingAdapter
import eu.toldi.infinityforlemmy.comment.Comment

/** Something in a list that shows a comment. The comment can change, for example when the user votes. */
interface CommentPlace {
    var comment: Comment
}

/** A list in which some or all of the rows show comments outside their posts. */
abstract class CommentPlacesAdapter<T : Any>(
    val rows: CommentRows,
    comparison: DiffUtil.ItemCallback<T>,
    @StringRes failureText: Int,
    retryLoadingMore: Runnable,
) : ListingAdapter<T, RecyclerView.ViewHolder>(comparison, rows.activity, rows.activity.customThemeWrapper, failureText, retryLoadingMore) {
    protected companion object {
        /** Marks a change of something that is there already, so that its row stays. */
        val CHANGE = Any()
    }

    /** The comment as it is now, or null if the list does not have it. */
    fun find(id: Int): Comment? = currentList?.firstNotNullOfOrNull { (it as? CommentPlace)?.comment?.takeIf { comment -> comment.id == id } }

    /** Shows the new state of a comment, wherever the list has it. */
    fun show(comment: Comment) = change({ it is CommentPlace && it.comment.id == comment.id }) { (it as CommentPlace).comment = comment }

    protected fun change(isMeant: (T) -> Boolean, effect: (T) -> Unit) {
        currentList?.forEachIndexed { position, item ->
            if (item != null && isMeant(item)) {
                effect(item)
                notifyItemChanged(position, CHANGE)
            }
        }
    }
}
