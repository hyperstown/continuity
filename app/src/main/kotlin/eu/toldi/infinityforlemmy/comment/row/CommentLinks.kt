package eu.toldi.infinityforlemmy.comment.row

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.bottomsheetfragments.UrlMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.databinding.ItemCommentLinkBinding
import eu.toldi.infinityforlemmy.markdown.TextLink
import eu.toldi.infinityforlemmy.utils.LemmyLink
import eu.toldi.infinityforlemmy.utils.MediaKind
import okhttp3.HttpUrl

/** The links of a comment once more below its text, where they are large enough to be hit easily. */
internal class CommentLinks(private val rows: CommentRows, private val list: LinearLayout) {
    private val items = ArrayList<ItemCommentLinkBinding>()

    /** @param text the view that shows the comment with the links */
    fun show(links: List<TextLink>, text: View) {
        val shown = links.take(MAX_LINKS)
        while (items.size < shown.size) {
            items += create()
        }
        items.forEachIndexed { position, item ->
            item.root.isVisible = position < shown.size
            shown.getOrNull(position)?.let { bind(item, it, text) }
        }
        list.isVisible = shown.isNotEmpty()
    }

    private fun create(): ItemCommentLinkBinding {
        val theme = rows.activity.customThemeWrapper
        val item = ItemCommentLinkBinding.inflate(LayoutInflater.from(list.context), list, true)
        rows.applyLook(item.commentLinkLabel, theme.linkColor)
        rows.applyLook(item.commentLinkAddress, theme.secondaryTextColor)
        item.commentLinkIcon.imageTintList = ColorStateList.valueOf(theme.commentIconAndInfoColor)
        item.root.strokeColor = theme.dividerColor
        return item
    }

    private fun bind(item: ItemCommentLinkBinding, link: TextLink, text: View) {
        val url = LemmyLink.readAddress(link.address, rows.actions.retrofit.baseURL)
        val address = (url?.toString() ?: link.address).replaceFirst(BEGINNING, "").removeSuffix("/")
        val isNamed = link.label.replaceFirst(BEGINNING, "").removeSuffix("/") != address
        item.commentLinkLabel.text = if (isNamed) link.label else address
        item.commentLinkAddress.text = address
        item.commentLinkAddress.isVisible = isNamed
        item.commentLinkIcon.setImageResource(getIcon(link.address, url))
        item.root.setOnClickListener { link.open(text) }
        item.root.setOnLongClickListener {
            UrlMenuBottomSheetFragment.show(rows.activity, link.address)
            true
        }
    }

    @DrawableRes
    private fun getIcon(address: String, url: HttpUrl?) = when (url?.let(LemmyLink::read)?.kind) {
        LemmyLink.Kind.COMMUNITY -> R.drawable.ic_subreddit_24dp
        LemmyLink.Kind.PERSON -> R.drawable.ic_user_24dp
        LemmyLink.Kind.POST, LemmyLink.Kind.COMMENT -> R.drawable.ic_comment_grey_24dp
        null -> when (MediaKind.of(null, address)) {
            MediaKind.IMAGE, MediaKind.GIF -> R.drawable.ic_image_24dp
            MediaKind.VIDEO -> R.drawable.ic_outline_video_24dp
            else -> R.drawable.ic_link_round_black_24dp
        }
    }

    private companion object {
        /** More than that would hide the discussion. */
        const val MAX_LINKS = 4
        /** Says nothing to people. */
        val BEGINNING = Regex("^(https?://|mailto:)")
    }
}
