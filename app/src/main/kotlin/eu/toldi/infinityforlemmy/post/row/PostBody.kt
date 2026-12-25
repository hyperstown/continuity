package eu.toldi.infinityforlemmy.post.row

import android.widget.TextView
import androidx.core.view.isVisible
import eu.toldi.infinityforlemmy.markdown.RowMarkdown
import eu.toldi.infinityforlemmy.post.Post

/** The whole text of a post. */
internal class PostBody(private val row: PostRow, private val view: TextView) {
    private val rows = row.rows
    private val markdown = RowMarkdown(rows.activity, rows.glide, rows.look.content,
        rows.settings.dataSaving && rows.settings.disablePreviews, limitsPictures = false)

    init {
        view.setOnLongClickListener {
            if (view.selectionStart == -1 && view.selectionEnd == -1) {
                row.post?.let(rows.actions::copyText)
            }
            true
        }
    }

    fun bind(post: Post) {
        val text = post.selfText.orEmpty()
        view.isVisible = text.isNotEmpty()
        markdown.show(view, text, post.isNSFW)
    }
}
