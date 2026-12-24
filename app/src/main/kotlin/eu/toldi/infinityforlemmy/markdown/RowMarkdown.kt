package eu.toldi.infinityforlemmy.markdown

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.text.Spanned
import android.widget.TextView
import androidx.annotation.ColorInt
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.core.MarkwonTheme

/**
 * Shows Markdown texts in the rows of a list. A tap on a link opens it, and a long press shows what else can be done with it.
 *
 * @param showsPicturesAsLinks whether pictures are only loaded once the user opens them
 */
class RowMarkdown(
    private val activity: BaseActivity,
    glide: RequestManager,
    @ColorInt private val color: Int,
    showsPicturesAsLinks: Boolean,
) {
    private class Shown(val markdown: String, val isNsfw: Boolean)

    private val markwon = MarkdownUtils.createFullRedditMarkwon(activity, Look(), color, color or 0xFF000000.toInt(), glide, { _, address ->
        if (!activity.isFinishing && !activity.isDestroyed) {
            UrlMenuBottomSheetFragment.newInstance(address).show(activity.supportFragmentManager, null)
        }
        true
    }, showsPicturesAsLinks)

    /** @param isNsfw whether the pictures in the text may be, too */
    fun show(view: TextView, markdown: String, isNsfw: Boolean) {
        // Setting it again would undo what the user has opened or selected.
        if ((view.tag as? Shown)?.markdown != markdown) {
            markwon.setMarkdown(view, markdown)
        }
        view.tag = Shown(markdown, isNsfw)
    }

    private inner class Look : AbstractMarkwonPlugin() {
        override fun beforeSetText(textView: TextView, markdown: Spanned) {
            activity.contentTypeface?.let(textView::setTypeface)
            textView.setTextColor(color)
            textView.highlightColor = Color.TRANSPARENT
        }

        override fun configureTheme(builder: MarkwonTheme.Builder) {
            builder.linkColor(activity.customThemeWrapper.linkColor)
        }

        override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
            builder.linkResolver { view, address ->
                activity.startActivity(Intent(activity, LinkResolverActivity::class.java).setData(Uri.parse(address))
                    .putExtra(LinkResolverActivity.EXTRA_IS_NSFW, (view.tag as? Shown)?.isNsfw == true))
            }
        }
    }
}
