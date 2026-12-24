package eu.toldi.infinityforlemmy.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R

/** What the buttons around a list of posts can do. */
enum class FeedAction(@DrawableRes val icon: Int, @StringRes val title: Int, val needsAccount: Boolean = false) {
    HOME(R.drawable.ic_home_black_24dp, R.string.home),
    SUBSCRIPTIONS(R.drawable.ic_subscritptions_bottom_app_bar_24dp, R.string.subscriptions),
    GROUPS(R.drawable.ic_multi_reddit_24dp, R.string.multi_reddits),
    INBOX(R.drawable.ic_inbox_24dp, R.string.inbox, needsAccount = true),
    PROFILE(R.drawable.ic_account_circle_24dp, R.string.profile, needsAccount = true),
    SUBMIT(R.drawable.ic_add_day_night_24dp, R.string.submit_post, needsAccount = true),
    REFRESH(R.drawable.ic_refresh_24dp, R.string.refresh),
    SORT(R.drawable.ic_sort_24dp, R.string.change_sort_type),
    LAYOUT(R.drawable.ic_post_layout_24dp, R.string.change_post_layout),
    SEARCH(R.drawable.ic_search_24dp, R.string.search),
    GO_TO_COMMUNITY(R.drawable.ic_subreddit_24dp, R.string.go_to_community),
    GO_TO_USER(R.drawable.ic_user_24dp, R.string.go_to_user),
    RANDOM(R.drawable.ic_random_24dp, R.string.random),
    HIDE_READ(R.drawable.ic_hide_read_posts_24dp, R.string.hide_read_posts, needsAccount = true),
    FILTER(R.drawable.ic_filter_24dp, R.string.filter_posts),
    UPVOTED(R.drawable.ic_arrow_upward_black_24dp, R.string.upvoted, needsAccount = true),
    DOWNVOTED(R.drawable.ic_arrow_downward_black_24dp, R.string.downvoted, needsAccount = true),
    HIDDEN(R.drawable.ic_outline_lock_24dp, R.string.hidden, needsAccount = true),
    SAVED(R.drawable.ic_outline_bookmarks_24dp, R.string.saved, needsAccount = true),
    TOP(R.drawable.ic_keyboard_double_arrow_up_24, R.string.go_to_top)
}

fun interface FeedActionListener {
    fun run(action: FeedAction)
}
