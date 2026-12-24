package eu.toldi.infinityforlemmy.post.row

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.post.Post

/** The post at the top of its own screen. */
class PostScreenAdapter(private val rows: PostRows, private val post: Post) : RecyclerView.Adapter<PostRow>() {
    override fun getItemCount() = 1

    override fun getItemViewType(position: Int) = rows.getType(post)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = rows.create(parent, viewType)

    override fun onBindViewHolder(row: PostRow, position: Int) = row.bind(post)

    override fun onViewRecycled(row: PostRow) = row.recycle()

    /** To be called after the post has changed. */
    fun showChange() = notifyItemChanged(0, PostRow.CHANGE)
}
