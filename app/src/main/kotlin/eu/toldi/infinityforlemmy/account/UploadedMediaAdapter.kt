package eu.toldi.infinityforlemmy.account

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.customviews.ColorDot
import eu.toldi.infinityforlemmy.databinding.ItemFavoriteThingDividerBinding
import eu.toldi.infinityforlemmy.databinding.ItemUploadedMediaBinding
import eu.toldi.infinityforlemmy.utils.LemmyImage
import eu.toldi.infinityforlemmy.utils.Utils
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import okhttp3.HttpUrl

/** What the user has uploaded, side by side and below the months in which they did it. */
class UploadedMediaAdapter(
    private val activity: BaseActivity,
    private val instance: HttpUrl,
    private val onTapped: (UploadedImage) -> Unit,
    private val onHeld: (UploadedImage) -> Unit,
) : ListAdapter<UploadedMediaAdapter.Cell, RecyclerView.ViewHolder>(COMPARISON) {
    sealed class Cell {
        data class Month(val title: String) : Cell()

        /** @property isSelected null as long as the user is not selecting anything */
        data class File(val item: UploadedImage, val isSelected: Boolean?) : Cell()
    }

    companion object {
        private const val MONTH = 0
        private const val FILE = 1
        private val MARK = Any()
        /** The longest side of the pictures in pixels. */
        private const val SIZE = 512

        private val COMPARISON = object : DiffUtil.ItemCallback<Cell>() {
            override fun areItemsTheSame(old: Cell, new: Cell) =
                if (old is Cell.File && new is Cell.File) old.item.alias == new.item.alias else old == new

            override fun areContentsTheSame(old: Cell, new: Cell) = old == new

            // Only the mark changes, so the picture does not have to be loaded again.
            override fun getChangePayload(old: Cell, new: Cell) = MARK
        }

        /** When it was uploaded, in the user's language. */
        fun describeTime(item: UploadedImage): String =
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(getTime(item))

        private fun getTime(item: UploadedImage) = Instant.ofEpochMilli(item.published).atZone(ZoneId.systemDefault())
    }

    private val theme = activity.customThemeWrapper

    /** Gives the months the whole width. */
    fun createLayout(columns: Int) = GridLayoutManager(activity, columns).apply {
        spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (getItemViewType(position) == MONTH) columns else 1
        }
    }

    /** @param selected the names of the selected files, or null while the user is not selecting */
    fun show(items: List<UploadedImage>, selected: Set<String>?, onShown: () -> Unit) {
        val month = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMM yyyy"))
        submitList(items.groupBy { YearMonth.from(getTime(it)) }.flatMap { (time, files) ->
            listOf(Cell.Month(time.format(month))) + files.map { Cell.File(it, selected?.contains(it.alias)) }
        }, onShown)
    }

    override fun getItemViewType(position: Int) = if (getItem(position) is Cell.Month) MONTH else FILE

    override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (type == MONTH) MonthHolder(ItemFavoriteThingDividerBinding.inflate(inflater, parent, false).root)
            else FileHolder(ItemUploadedMediaBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = when (val cell = getItem(position)) {
        is Cell.Month -> (holder as MonthHolder).text.text = cell.title
        is Cell.File -> (holder as FileHolder).bind(cell)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: List<Any>) {
        val cell = getItem(position)
        if (payloads.isNotEmpty() && cell is Cell.File) (holder as FileHolder).mark(cell) else onBindViewHolder(holder, position)
    }

    private inner class MonthHolder(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(R.id.divider_text_view_item_favorite_thing_divider)

        init {
            text.setTextColor(theme.secondaryTextColor)
            activity.typeface?.let(text::setTypeface)
            ViewCompat.setAccessibilityHeading(view, true)
        }
    }

    private inner class FileHolder(private val views: ItemUploadedMediaBinding) : RecyclerView.ViewHolder(views.root),
        RequestListener<Drawable> {
        private val chosen = ColorDot.create(activity, theme.colorAccent, Color.WHITE)
        private val offered = ColorDot.create(activity, 0x66000000, Color.WHITE)

        init {
            views.picture.setBackgroundColor(theme.cardViewBackgroundColor)
            itemView.setOnClickListener { getFile()?.let(onTapped) }
            itemView.setOnLongClickListener {
                getFile()?.let(onHeld)
                true
            }
            ViewCompat.replaceAccessibilityAction(itemView, AccessibilityActionCompat.ACTION_LONG_CLICK, activity.getString(R.string.select), null)
        }

        private fun getFile() = bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }?.let { (getItem(it) as Cell.File).item }

        fun bind(cell: Cell.File) {
            val item = cell.item
            itemView.contentDescription =
                activity.getString(if (item.isVideo) R.string.uploads_video else R.string.uploads_picture, describeTime(item))
            views.video.isVisible = item.isVideo
            views.picture.scaleType = ImageView.ScaleType.CENTER_CROP
            Glide.with(activity).load(LemmyImage.thumbnail(item.url(instance), SIZE)).listener(this).into(views.picture)
            mark(cell)
        }

        fun mark(cell: Cell.File) {
            val isSelected = cell.isSelected == true
            itemView.isSelected = isSelected
            views.picture.scaleX = if (isSelected) 0.8f else 1f
            views.picture.scaleY = views.picture.scaleX
            views.mark.isVisible = cell.isSelected != null
            views.mark.background = if (isSelected) chosen else offered
            views.mark.setImageDrawable(if (isSelected) Utils.getTintedDrawable(activity, R.drawable.ic_check_24dp, theme.fabIconColor) else null)
        }

        /** The instance has no still of some videos, and none of a file that is gone. */
        override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>?, isFirstResource: Boolean): Boolean {
            views.picture.scaleType = ImageView.ScaleType.CENTER
            views.picture.setImageDrawable(Utils.getTintedDrawable(activity, R.drawable.ic_error_outline_black_24dp, theme.secondaryTextColor))
            return true
        }

        override fun onResourceReady(
            resource: Drawable, model: Any?, target: Target<Drawable>?, dataSource: DataSource?, isFirstResource: Boolean
        ) = false
    }
}
