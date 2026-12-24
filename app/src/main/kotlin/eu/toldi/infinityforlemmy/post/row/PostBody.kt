package eu.toldi.infinityforlemmy.post.row

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Spanned
import android.view.View
import android.widget.TextView
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.markdown.MarkdownUtils
import eu.toldi.infinityforlemmy.post.Post
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.core.MarkwonTheme

/** The whole text of a post. */
internal class PostBody(private val row: PostRow, private val view: TextView) {
    private val rows = row.rows
    private val look = rows.look
    private var shown: String? = null

    private val markwon = MarkdownUtils.createFullRedditMarkwon(rows.activity, object : AbstractMarkwonPlugin() {
        override fun configureTheme(builder: MarkwonTheme.Builder) {
            builder.linkColor(look.link)
        }

        override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
            builder.linkResolver { _, link ->
                rows.activity.startActivity(Intent(rows.activity, LinkResolverActivity::class.java).setData(Uri.parse(link))
                    .putExtra(LinkResolverActivity.EXTRA_IS_NSFW, row.post?.isNSFW == true))
            }
        }

        override fun beforeSetText(textView: TextView, markdown: Spanned) {
            look.apply(textView, look.content, look.contentTypeface)
            textView.highlightColor = Color.TRANSPARENT
        }
    }, look.content, look.content or 0xFF000000.toInt(), rows.glide, { _, link ->
        if (!rows.activity.isFinishing && !rows.activity.isDestroyed) {
            UrlMenuBottomSheetFragment().apply {
                arguments = Bundle().apply { putString(UrlMenuBottomSheetFragment.EXTRA_URL, link) }
            }.show(rows.activity.supportFragmentManager, null)
        }
        true
    }, rows.settings.dataSaving && rows.settings.disablePreviews)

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
        view.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        if (text != shown) {
            // Setting it again would undo what the user has opened or selected.
            shown = text
            markwon.setMarkdown(view, text)
        }
    }
}
