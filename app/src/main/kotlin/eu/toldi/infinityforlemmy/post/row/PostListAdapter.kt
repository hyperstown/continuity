package eu.toldi.infinityforlemmy.post.row

import android.view.ViewGroup
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.videoautoplay.CacheManager

/** The posts of a list. The list remembers how far their videos played, too. */
class PostListAdapter(private val rows: PostRows) : PagingDataAdapter<Post, PostRow>(COMPARISON), CacheManager {
    private var list: RecyclerView? = null

    override fun getItemViewType(position: Int) = rows.getType(peek(position))

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = rows.create(parent, viewType)

    override fun onBindViewHolder(row: PostRow, position: Int) {
        getItem(position)?.let(row::bind)
    }

    override fun onViewRecycled(row: PostRow) = row.recycle()

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        list = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        list = null
        super.onDetachedFromRecyclerView(recyclerView)
    }

    override fun onViewDetachedFromWindow(row: PostRow) {
        super.onViewDetachedFromWindow(row)
        val list = list ?: return
        val post = row.post ?: return
        val leavesAtTheTop = list.scrollState != RecyclerView.SCROLL_STATE_IDLE && row.itemView.bottom < list.height / 2
        if (rows.settings.markAsReadOnScroll && leavesAtTheTop) {
            // The list must not change while it scrolls.
            list.post { rows.actions.markAsRead(post) }
        }
    }

    /** Where the post is in the list, or [RecyclerView.NO_POSITION]. */
    fun find(postId: Int) = snapshot().indexOfFirst { it?.id == postId }

    /** Shows the new state of a post if the list has it. */
    fun show(post: Post) {
        val position = find(post.id)
        if (position != RecyclerView.NO_POSITION) {
            peek(position)?.update(post)
            notifyItemChanged(position, PostRow.CHANGE)
        }
    }

    // For the videos

    override fun getKeyForOrder(order: Int): Any? = if (order in 0 until itemCount) peek(order)?.id else null

    override fun getOrderForKey(key: Any): Int? = (key as? Int)?.let(::find)?.takeIf { it != RecyclerView.NO_POSITION }

    private companion object {
        val COMPARISON = object : DiffUtil.ItemCallback<Post>() {
            override fun areItemsTheSame(old: Post, new: Post) = old.id == new.id

            override fun areContentsTheSame(old: Post, new: Post) = old === new

            override fun getChangePayload(old: Post, new: Post): Any = PostRow.CHANGE
        }
    }
}
