package eu.toldi.infinityforlemmy.navigation

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ItemDrawerEntryBinding
import eu.toldi.infinityforlemmy.databinding.ItemDrawerTitleBinding
import eu.toldi.infinityforlemmy.utils.Utils

/** A line in the navigation drawer. */
class DrawerEntry(
    val text: CharSequence,
    /** A symbol; 0 for a picture. */
    @DrawableRes val icon: Int,
    /** The address of the picture of a community or an account, if it has one. */
    val picture: String? = null,
    val open: () -> Unit
)

class DrawerHolder<T : ViewBinding>(val views: T) : RecyclerView.ViewHolder(views.root)

/** Lines of the navigation drawer, below a title that folds them away on a tap. */
class DrawerSection(
    private val activity: BaseActivity,
    private val theme: CustomThemeWrapper,
    /** 0 for no title. */
    @StringRes private val title: Int
) : RecyclerView.Adapter<DrawerHolder<*>>() {
    private var entries = emptyList<DrawerEntry>()
    private var isFoldedAtFirst = false
    private var isFolded = false
    private val titleCount = if (title == 0) 0 else 1

    /** @param foldAtFirst what the settings say; it matters again as soon as the user changes it there */
    fun show(entries: List<DrawerEntry>, foldAtFirst: Boolean) {
        this.entries = entries
        if (foldAtFirst != isFoldedAtFirst) {
            isFoldedAtFirst = foldAtFirst
            isFolded = foldAtFirst
        }
        notifyDataSetChanged()
    }

    override fun getItemCount() = if (entries.isEmpty()) 0 else titleCount + if (isFolded) 0 else entries.size

    override fun getItemViewType(position: Int) = if (position < titleCount) R.layout.item_drawer_title else R.layout.item_drawer_entry

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DrawerHolder<*> {
        val inflater = activity.layoutInflater
        if (viewType == R.layout.item_drawer_title) {
            return DrawerHolder(ItemDrawerTitleBinding.inflate(inflater, parent, false).apply {
                titleTextView.setText(title)
                paint(titleTextView, theme.secondaryTextColor)
                arrowImageView.imageTintList = ColorStateList.valueOf(theme.secondaryTextColor)
                ViewCompat.setAccessibilityHeading(root, true)
                root.setOnClickListener { fold() }
            })
        }
        return DrawerHolder(ItemDrawerEntryBinding.inflate(inflater, parent, false).apply { paint(textView, theme.primaryTextColor) })
    }

    private fun paint(view: TextView, color: Int) {
        activity.typeface?.let(view::setTypeface)
        view.setTextColor(color)
    }

    private fun fold() {
        isFolded = !isFolded
        notifyItemChanged(0)
        if (isFolded) {
            notifyItemRangeRemoved(titleCount, entries.size)
        } else {
            notifyItemRangeInserted(titleCount, entries.size)
        }
    }

    override fun onBindViewHolder(holder: DrawerHolder<*>, position: Int) {
        when (val views = holder.views) {
            is ItemDrawerTitleBinding -> showFolding(views)
            is ItemDrawerEntryBinding -> show(views, entries[position - titleCount])
        }
    }

    private fun showFolding(views: ItemDrawerTitleBinding) {
        views.arrowImageView.setImageResource(
            if (isFolded) R.drawable.ic_baseline_arrow_drop_down_24dp else R.drawable.ic_baseline_arrow_drop_up_24dp)
        ViewCompat.setStateDescription(views.root, activity.getString(if (isFolded) R.string.collapsed else R.string.expanded))
    }

    private fun show(views: ItemDrawerEntryBinding, entry: DrawerEntry) {
        views.textView.text = entry.text
        if (entry.icon == 0) {
            views.iconImageView.imageTintList = null
            Utils.showIcon(views.iconImageView, entry.picture)
        } else {
            // The view may still be waiting for the picture of another line.
            Glide.with(views.iconImageView).clear(views.iconImageView)
            views.iconImageView.imageTintList = ColorStateList.valueOf(theme.primaryIconColor)
            views.iconImageView.setImageResource(entry.icon)
        }
        views.root.setOnClickListener { _: View -> entry.open() }
    }
}
