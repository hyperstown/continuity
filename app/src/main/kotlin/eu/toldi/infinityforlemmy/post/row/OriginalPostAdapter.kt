package eu.toldi.infinityforlemmy.post.row

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.databinding.ItemOriginalPostBinding
import eu.toldi.infinityforlemmy.post.Post

/** The post that another one was made from, as soon as it is known. It belongs below that one. */
class OriginalPostAdapter(private val rows: PostRows) : RecyclerView.Adapter<OriginalPostAdapter.Holder>() {
    class Holder(view: View, internal val row: PostRow) : RecyclerView.ViewHolder(view)

    var post: Post? = null
        set(value) {
            val hadPost = field != null
            field = value
            when {
                value == null -> if (hadPost) notifyItemRemoved(0)
                hadPost -> notifyItemChanged(0, PostRow.CHANGE)
                else -> notifyItemInserted(0)
            }
        }

    override fun getItemCount() = if (post == null) 0 else 1

    override fun getItemViewType(position: Int) = rows.getType(post)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val views = ItemOriginalPostBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        rows.look.apply(views.heading, rows.look.secondary)
        val row = rows.create(views.root, viewType)
        views.root.addView(row.itemView)
        return Holder(views.root, row)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.row.bind(post!!)

    override fun onViewRecycled(holder: Holder) = holder.row.recycle()
}
