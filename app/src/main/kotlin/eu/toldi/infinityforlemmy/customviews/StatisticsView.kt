package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.community.CommunityStats
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ItemStatisticBinding
import eu.toldi.infinityforlemmy.site.SiteStatistics
import eu.toldi.infinityforlemmy.user.UserStats

/** How many posts, comments and so on there are in a community, on an instance or by a person. Two numbers are side by side. */
class StatisticsView(context: Context, attributes: AttributeSet?) : LinearLayout(context, attributes) {
    init {
        orientation = VERTICAL
    }

    fun show(statistics: CommunityStats, theme: CustomThemeWrapper, typeface: Typeface?) = show(theme, typeface,
        R.drawable.ic_person_24 to context.getString(R.string.subscribers_number_detail, statistics.subscribers),
        R.drawable.ic_bolt_24 to context.getString(R.string.active_users_number_detail, statistics.activeUsers),
        R.drawable.ic_post_add_24 to context.getString(R.string.post_count_detail, statistics.posts),
        R.drawable.ic_comment_black_24 to context.getString(R.string.comment_count_detail, statistics.comments))

    fun show(statistics: SiteStatistics, theme: CustomThemeWrapper, typeface: Typeface?) = show(theme, typeface,
        R.drawable.ic_person_24 to context.getString(R.string.user_number_detail, statistics.users),
        R.drawable.ic_bolt_24 to context.getString(R.string.active_users_number_detail, statistics.users_active),
        R.drawable.ic_post_add_24 to context.getString(R.string.post_count_detail, statistics.posts),
        R.drawable.ic_comment_black_24 to context.getString(R.string.comment_count_detail, statistics.comments),
        R.drawable.ic_groups_24 to context.getString(R.string.community_number_detail, statistics.communities))

    /** @param joined a text with the date */
    fun show(statistics: UserStats, joined: String, theme: CustomThemeWrapper, typeface: Typeface?) = show(theme, typeface,
        R.drawable.ic_post_add_24 to context.getString(R.string.post_count_detail, statistics.postCount),
        R.drawable.ic_comment_black_24 to context.getString(R.string.comment_count_detail, statistics.commentCount),
        R.drawable.ic_cake_24 to joined)

    private fun show(theme: CustomThemeWrapper, typeface: Typeface?, vararg entries: Pair<Int, String>) {
        removeAllViews()
        for (pair in entries.toList().chunked(2)) {
            val row = LinearLayout(context)
            for ((icon, text) in pair) {
                val view = ItemStatisticBinding.inflate(LayoutInflater.from(context), row, true).root
                view.text = text
                view.setTextColor(theme.primaryTextColor)
                typeface?.let { view.typeface = it }
                view.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
                TextViewCompat.setCompoundDrawableTintList(view, ColorStateList.valueOf(theme.primaryTextColor))
            }
            addView(row)
        }
        isVisible = true
    }
}
