package eu.toldi.infinityforlemmy.post.row

import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import androidx.core.text.HtmlCompat
import androidx.core.view.isVisible
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.post.Post

/** What the page that a post links to says about itself, as far as the post does not say the same. */
internal class PostPage(private val row: PostRow, private val view: View) {
    private val title: TextView = view.findViewById(R.id.post_page_title)
    private val description: TextView = view.findViewById(R.id.post_page_description)

    init {
        val look = row.rows.look
        look.apply(title, look.content, Typeface.create(look.contentTypeface, Typeface.BOLD))
        look.apply(description, look.secondary, look.contentTypeface)
        view.setOnClickListener { row.post?.let(row.rows::openMedia) }
    }

    fun bind(post: Post) {
        val isPage = post.postType == Post.LINK_TYPE || post.postType == Post.NO_PREVIEW_LINK_TYPE
        title.text = post.pageTitle.trim().takeIf { isPage && !it.equals(post.title.trim(), true) }
        // Websites write it for browsers, with signs such as &amp;.
        description.text = if (isPage) HtmlCompat.fromHtml(post.pageDescription, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() else null
        for (text in listOf(title, description)) {
            text.isVisible = text.text.isNotEmpty()
        }
        view.isVisible = title.isVisible || description.isVisible
    }
}
