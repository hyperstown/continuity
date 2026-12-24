package eu.toldi.infinityforlemmy.post.row

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.widget.TextView
import eu.toldi.infinityforlemmy.CustomTextView
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper

/** The colours and fonts of posts. */
internal class PostLook(activity: BaseActivity) {
    private val theme = activity.customThemeWrapper

    val typeface: Typeface? = activity.typeface
    val titleTypeface: Typeface? = activity.titleTypeface
    val contentTypeface: Typeface? = activity.contentTypeface

    val accent = theme.colorAccent
    val title = theme.postTitleColor
    val readTitle = theme.readPostTitleColor
    val content = theme.postContentColor
    val readContent = theme.readPostContentColor
    val secondary = theme.secondaryTextColor
    val link = theme.linkColor
    val community = theme.subreddit
    val author = theme.username
    val moderator = theme.moderator
    val admin = theme.admin
    val pin = theme.stickiedPostIconTint
    val lock = theme.lockedIconTint
    val ratio = theme.upvoteRatioIconTint
    val divider = theme.dividerColor

    val background = theme.cardViewBackgroundColor
    val readBackground = theme.readPostCardViewBackgroundColor
    val filledBackground = theme.filledCardViewBackgroundColor
    val readFilledBackground = theme.readPostFilledCardViewBackgroundColor

    val type = theme.postTypeBackgroundColor to theme.postTypeTextColor
    val nsfw = theme.nsfwBackgroundColor to theme.nsfwTextColor

    val button = theme.postIconAndInfoColor
    val upvoted = theme.upvoted
    val downvoted = theme.downvoted

    val sign = theme.mediaIndicatorIconColor
    val signBackground = theme.mediaIndicatorBackgroundColor
    val placeholder = theme.noPreviewPostTypeIconTint
    val placeholderBackground = theme.noPreviewPostTypeBackgroundColor

    fun apply(view: TextView, color: Int, typeface: Typeface? = this.typeface) {
        view.setTextColor(color)
        typeface?.let(view::setTypeface)
    }

    /** @param colors those of the background and the text */
    fun applyToChip(chip: CustomTextView, colors: Pair<Int, Int>) {
        chip.setBackgroundColor(colors.first)
        apply(chip, colors.second)
    }

    companion object {
        fun tint(color: Int): ColorStateList = ColorStateList.valueOf(color)

        /** For what belongs to a name, but matters less. */
        fun darker(color: Int): Int = CustomThemeWrapper.darkenColor(color, 0.7f)
    }
}
