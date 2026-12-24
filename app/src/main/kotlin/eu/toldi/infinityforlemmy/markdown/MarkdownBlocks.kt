package eu.toldi.infinityforlemmy.markdown

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.text.Spanned
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity
import eu.toldi.infinityforlemmy.bottomsheetfragments.CopyTextBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.core.MarkwonTheme

/**
 * Shows a long Markdown text in [list], with one row for each of its paragraphs, pictures and tables. A long press on it
 * offers to copy the text, and one on a link shows what can be done with that.
 */
class MarkdownBlocks(
    private val activity: BaseActivity,
    list: RecyclerView,
    settings: SharedPreferences,
    private val theme: CustomThemeWrapper,
    @ColorInt private val textColor: Int = theme.primaryTextColor,
) {
    private val rows = MarkdownUtils.createTablesAdapter()
    private val markwon = MarkdownUtils.createTablesAdapterMarkwon(activity, Look(), Glide.with(activity), { _, address ->
        UrlMenuBottomSheetFragment.newInstance(address).show(activity.supportFragmentManager, null)
        true
    }, SharedPreferencesUtils.showsPicturesAsLinks(activity, settings))
    private var text = ""

    init {
        list.layoutManager = LinearLayoutManagerBugFixed(activity)
        list.adapter = rows
    }

    fun show(markdown: String) {
        text = markdown
        rows.setMarkdown(markwon, markdown)
        rows.notifyDataSetChanged()
    }

    private inner class Look : AbstractMarkwonPlugin() {
        override fun beforeSetText(textView: TextView, markdown: Spanned) {
            activity.contentTypeface?.let(textView::setTypeface)
            textView.setTextColor(textColor)
            textView.setOnLongClickListener {
                if (!textView.hasSelection()) {
                    CopyTextBottomSheetFragment.show(activity.supportFragmentManager, null, text)
                }
                true
            }
        }

        override fun configureTheme(builder: MarkwonTheme.Builder) {
            builder.linkColor(theme.linkColor)
        }

        override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
            builder.linkResolver { _, address ->
                activity.startActivity(Intent(activity, LinkResolverActivity::class.java).setData(Uri.parse(address)))
            }
        }
    }
}
