package eu.toldi.infinityforlemmy.post.row

import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import com.nex3z.flowlayout.FlowLayout
import eu.toldi.infinityforlemmy.CustomTextView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.bottomsheetfragments.CrosspostsBottomSheetFragment
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.Utils
import java.text.NumberFormat

/** What kind of post it is, what state it is in, and when it was written. */
internal class PostLabels(private val row: PostRow, view: View, isCompact: Boolean) {
    private val rows = row.rows
    private val look = rows.look
    private val chips: FlowLayout = view.findViewById(R.id.post_chips)
    // One of the layouts has the time in its header, and of the chips only those that make a post special.
    private val hasAllChips = view.findViewById<View>(R.id.post_time) != null
    private val time: TextView = view.findViewById(if (hasAllChips) R.id.post_time else R.id.post_time_in_header)
    private val type: CustomTextView = chips.findViewById(R.id.post_type)
    private val nsfw: CustomTextView = chips.findViewById(R.id.post_nsfw)
    private val state: CustomTextView = chips.findViewById(R.id.post_state)
    private val ratio: TextView = chips.findViewById(R.id.post_ratio)
    private val crossposts: TextView = chips.findViewById(R.id.post_crossposts)
    private val lock: ImageView = chips.findViewById(R.id.post_lock)

    init {
        look.apply(time, look.secondary)
        time.visibility = View.VISIBLE
        look.applyToChip(type, look.type)
        look.applyToChip(nsfw, look.nsfw)
        look.applyToChip(state, look.nsfw)
        look.apply(ratio, look.secondary)
        ratio.setCompoundDrawablesRelativeWithIntrinsicBounds(
            Utils.getTintedDrawable(rows.activity, R.drawable.ic_upvote_ratio, look.ratio), null, null, null)
        look.apply(crossposts, look.secondary)
        crossposts.setCompoundDrawablesRelativeWithIntrinsicBounds(
            Utils.getTintedDrawable(rows.activity, R.drawable.ic_crosspost_18dp, look.secondary), null, null, null)
        crossposts.setOnClickListener { row.post?.let { CrosspostsBottomSheetFragment.show(rows.activity, it.crossposts) } }
        lock.setColorFilter(look.lock)
        if (rows.isFilteredByLabels) {
            type.setOnClickListener { row.post?.let { post -> rows.listener.showOnly(post.postType) } }
            nsfw.setOnClickListener { rows.listener.showOnlyNsfw() }
        }
        if (rows.place == PostRows.Place.SCREEN) {
            time.setOnClickListener {
                row.post?.editedTimeMillis?.takeIf { it > 0 }?.let {
                    Toast.makeText(rows.activity, rows.activity.getString(R.string.edited_time, rows.describeTime(it)), Toast.LENGTH_SHORT).show()
                }
            }
        }
        if (isCompact) {
            chips.childSpacing = rows.pixels(8)
            val size = TypedValue()
            rows.activity.theme.resolveAttribute(R.attr.font_10, size, true)
            for (chip in listOf(type, nsfw, state, ratio, crossposts)) {
                chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, size.getDimension(rows.activity.resources.displayMetrics))
            }
        }
    }

    fun bind(post: Post) {
        val settings = rows.settings
        type.setText(nameOf(post.postType))
        show(type, hasAllChips && !settings.hideType)
        show(nsfw, post.isNSFW)
        if (post.isRemoved || post.isDeleted) {
            state.setText(if (post.isRemoved) R.string.post_removed else R.string.post_deleted)
        }
        show(state, post.isRemoved || post.isDeleted)
        ratio.text = NumberFormat.getPercentInstance().format(post.upvoteRatio / 100.0)
        show(ratio, hasAllChips && !settings.hideRatio)
        val others = post.crossposts.size
        crossposts.text = NumberFormat.getInstance().format(others)
        crossposts.contentDescription = rows.activity.resources.getQuantityString(R.plurals.n_crossposts, others, others)
        show(crossposts, others > 0)
        show(lock, post.isLocked)
        if (!hasAllChips) {
            show(chips, post.isNSFW || post.isRemoved || post.isDeleted || post.isLocked || others > 0)
        }

        val written = rows.describeTime(post.postTimeMillis)
        time.text = if (post.editedTimeMillis > 0) rows.activity.getString(R.string.time_and_edited, written) else written
    }

    private fun show(view: View, isShown: Boolean) {
        view.visibility = if (isShown) View.VISIBLE else View.GONE
    }

    companion object {
        @StringRes
        fun nameOf(postType: Int) = when (postType) {
            Post.TEXT_TYPE -> R.string.text
            Post.IMAGE_TYPE -> R.string.image
            Post.VIDEO_TYPE -> R.string.video
            Post.GIF_TYPE -> R.string.gif
            Post.GALLERY_TYPE -> R.string.gallery
            else -> R.string.link
        }
    }
}
