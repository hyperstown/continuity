package eu.toldi.infinityforlemmy.markdown

import android.graphics.Color
import android.text.Spanned
import android.view.View
import android.widget.TextView
import androidx.annotation.ColorInt
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.activities.BaseActivity
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tables.TableRowSpan

/**
 * Shows Markdown texts in single views, such as the rows of a list.
 *
 * @param showsPicturesAsLinks whether pictures are only loaded once the user opens them
 * @param limitsPictures whether pictures are not higher than on Lemmy's website, which gives them two fifths of the screen
 */
class RowMarkdown @JvmOverloads constructor(
    activity: BaseActivity,
    glide: RequestManager,
    @ColorInt color: Int,
    showsPicturesAsLinks: Boolean,
    limitsPictures: Boolean = true,
    @ColorInt linkColor: Int = activity.customThemeWrapper.linkColor,
) {
    private class Shown(val markdown: String, val isNsfw: Boolean)

    private val look = object : MarkdownRenderer.Look(activity, color, linkColor) {
        override fun isNsfw(view: View) = (view.tag as? Shown)?.isNsfw == true

        override fun beforeSetText(view: TextView, text: Spanned) {
            super.beforeSetText(view, text)
            view.highlightColor = Color.TRANSPARENT
        }
    }
    private val markwon = MarkdownRenderer.build(look, glide, TablePlugin.create(activity), showsPicturesAsLinks,
        if (limitsPictures) activity.resources.displayMetrics.heightPixels * 2 / 5 else 0)

    /** @param isNsfw whether the pictures in the text may be, too */
    fun show(view: TextView, markdown: String, isNsfw: Boolean) {
        // Setting it again would undo what the user has opened or selected.
        if ((view.tag as? Shown)?.markdown != markdown) {
            markwon.setMarkdown(view, markdown)
            // Tables are drawn, so a screen reader does not find them in the text itself.
            view.contentDescription = if (hasTables(view.text)) LemmyMarkdown.toPreviewText(markdown) else null
        }
        view.tag = Shown(markdown, isNsfw)
    }

    private fun hasTables(text: CharSequence) =
        (text as? Spanned)?.getSpans(0, text.length, TableRowSpan::class.java).orEmpty().isNotEmpty()
}
