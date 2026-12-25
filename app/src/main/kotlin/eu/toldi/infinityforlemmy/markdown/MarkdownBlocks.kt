package eu.toldi.infinityforlemmy.markdown

import android.content.SharedPreferences
import android.text.Spanned
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.bottomsheetfragments.CopyTextBottomSheetFragment
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import io.noties.markwon.recycler.MarkwonAdapter
import io.noties.markwon.recycler.table.TableEntry
import io.noties.markwon.recycler.table.TableEntryPlugin
import org.commonmark.ext.gfm.tables.TableBlock

/**
 * Shows a long Markdown text in [list], with one row for each of its paragraphs, pictures and tables. A long press on it
 * offers to copy the text.
 */
class MarkdownBlocks @JvmOverloads constructor(
    activity: BaseActivity,
    list: RecyclerView,
    settings: SharedPreferences,
    @ColorInt textColor: Int = activity.customThemeWrapper.primaryTextColor,
) {
    private var markdown = ""
    private val rows = MarkwonAdapter.builder(R.layout.adapter_default_entry, R.id.markdown_text)
        .include(TableBlock::class.java, TableEntry.create {
            it.tableLayout(R.layout.adapter_table_block, R.id.table_layout).textLayoutIsRoot(R.layout.view_table_entry_cell)
        }).build()
    private val look = object : MarkdownRenderer.Look(activity, textColor) {
        override fun beforeSetText(view: TextView, text: Spanned) {
            super.beforeSetText(view, text)
            view.setOnLongClickListener {
                if (!view.hasSelection()) {
                    CopyTextBottomSheetFragment.show(activity, markdown)
                }
                true
            }
        }
    }
    // These rows need tables as views: they crash if a table is a part of the text.
    private val markwon = MarkdownRenderer.build(look, Glide.with(activity), TableEntryPlugin.create(activity),
        SharedPreferencesUtils.showsPicturesAsLinks(activity, settings), 0)

    init {
        list.layoutManager = LinearLayoutManagerBugFixed(activity)
        list.adapter = rows
    }

    fun show(markdown: String) {
        this.markdown = markdown
        rows.setMarkdown(markwon, markdown)
        rows.notifyDataSetChanged()
    }
}
