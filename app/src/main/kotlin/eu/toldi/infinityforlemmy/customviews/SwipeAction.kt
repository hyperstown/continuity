package eu.toldi.infinityforlemmy.customviews

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R

/**
 * What the user can do with a post or a comment by pulling it to a side.
 *
 * @property value how the settings remember it
 */
enum class SwipeAction(
    val value: String,
    @DrawableRes private val icon: Int,
    /** 0 if posts do not have it. */
    @StringRes private val titleForPosts: Int,
    @StringRes private val titleForComments: Int,
) {
    UPVOTE("0", R.drawable.ic_arrow_upward_black_24dp, R.string.upvote, R.string.upvote),
    DOWNVOTE("1", R.drawable.ic_arrow_downward_black_24dp, R.string.downvote, R.string.downvote),
    REPLY("reply", R.drawable.ic_reply_24dp, R.string.settings_category_comment_title, R.string.reply),
    SAVE("save", R.drawable.ic_bookmark_border_24dp, R.string.action_save_post, R.string.save_comment),
    SHARE("share", R.drawable.ic_share_24dp, R.string.share, R.string.share),
    /** Hides a post or folds a comment. There is nothing to fold in the inbox, where it marks the comment as read. */
    HIDE("2", R.drawable.ic_hide_read_posts_24dp, R.string.action_hide_post, R.string.swipe_action_fold),
    FOLD_THREAD("fold_thread", R.drawable.ic_keyboard_double_arrow_up_24, 0, R.string.fold_thread),
    NONE("none", 0, R.string.swipe_action_none, R.string.swipe_action_none);

    @StringRes
    fun getTitle(isForPosts: Boolean) = if (isForPosts) titleForPosts else titleForComments

    @DrawableRes
    fun getIcon(isForPosts: Boolean) = if (this == HIDE && !isForPosts) R.drawable.ic_expand_less_grey_24dp else icon

    companion object {
        /** Those that the user can choose from. */
        fun all(isForPosts: Boolean) = values().filter { it.getTitle(isForPosts) != 0 }

        fun of(value: String?) = values().firstOrNull { it.value == value } ?: NONE
    }
}
