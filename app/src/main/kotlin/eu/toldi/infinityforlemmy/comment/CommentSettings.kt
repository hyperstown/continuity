package eu.toldi.infinityforlemmy.comment

import android.content.Context
import android.content.SharedPreferences
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils

/**
 * The settings that shape comments, as they were at one moment. A screen reads them again whenever it becomes visible and
 * compares them with those that it was built with.
 */
data class CommentSettings(
    val hasAvatars: Boolean,
    val displayNames: Boolean,
    val marksNewAccounts: Boolean,
    val hideInstances: Boolean,
    val elapsedTime: Boolean,
    val timeFormat: String,
    val picturesAsLinks: Boolean,
    /** Whether the links of a comment are once more below it. */
    val repeatsLinks: Boolean,
    val hideVotes: Boolean,
    val absoluteVotes: Boolean,
    val hideDownvotes: Boolean,
    val separateVotes: Boolean,
    val voteButtonsOnTheRight: Boolean,
    /** Whether the buttons are only there once the user asks for them. */
    val buttonsHidden: Boolean,
    val tapHidesButtons: Boolean,
    /** Whether a tap folds and a long press hides the buttons, instead of the other way round. */
    val swapTaps: Boolean,
    /** Comments that are at least so deep have fewer buttons. */
    val fewerButtonsFrom: Int,
    /** Whether only one line is left of a comment that the user folds. */
    val foldCompletely: Boolean,
    val alwaysCountReplies: Boolean,
    /** Whether there is one line beside a comment, instead of one for each that it is below. */
    val oneLine: Boolean,
    val dividers: Boolean,
    /** Whether there is a gap before each comment on the post itself. */
    val gaps: Boolean,
) {
    companion object {
        @JvmStatic
        fun read(context: Context, settings: SharedPreferences, currentAccount: SharedPreferences): CommentSettings {
            val hideDownvotes = !currentAccount.getBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, true)
            val hasDividers = settings.getBoolean(SharedPreferencesUtils.SHOW_COMMENT_DIVIDER, false)
            val hasGaps = settings.getString(SharedPreferencesUtils.COMMENT_DIVIDER_TYPE, "0") == "1"
            return CommentSettings(
                hasAvatars = settings.getBoolean(SharedPreferencesUtils.SHOW_AUTHOR_AVATAR, false),
                displayNames = settings.getBoolean(SharedPreferencesUtils.COMMENT_DISPLAY_NAME_INSTEAD_OF_USERNAME, true),
                marksNewAccounts = settings.getBoolean(SharedPreferencesUtils.MARK_NEW_ACCOUNTS, true),
                hideInstances = settings.getBoolean(SharedPreferencesUtils.COMMENT_HIDE_USER_INSTANCE, false),
                elapsedTime = settings.getBoolean(SharedPreferencesUtils.SHOW_ELAPSED_TIME_KEY, false),
                timeFormat = settings.getString(SharedPreferencesUtils.TIME_FORMAT_KEY, SharedPreferencesUtils.TIME_FORMAT_DEFAULT_VALUE)!!,
                picturesAsLinks = SharedPreferencesUtils.showsPicturesAsLinks(context, settings)
                        || settings.getBoolean(SharedPreferencesUtils.COMMENT_IMAGES_AS_LINKS, false),
                repeatsLinks = settings.getBoolean(SharedPreferencesUtils.REPEAT_COMMENT_LINKS, false),
                hideVotes = settings.getBoolean(SharedPreferencesUtils.HIDE_THE_NUMBER_OF_VOTES_IN_COMMENTS, false),
                absoluteVotes = settings.getBoolean(SharedPreferencesUtils.SHOW_ABSOLUTE_NUMBER_OF_VOTES, true),
                hideDownvotes = hideDownvotes,
                separateVotes = settings.getBoolean(SharedPreferencesUtils.COMMENT_SEPARATE_UP_AND_DOWN_VOTES, false) && !hideDownvotes,
                voteButtonsOnTheRight = settings.getBoolean(SharedPreferencesUtils.VOTE_BUTTONS_ON_THE_RIGHT_KEY, false),
                buttonsHidden = settings.getBoolean(SharedPreferencesUtils.COMMENT_TOOLBAR_HIDDEN, false),
                tapHidesButtons = settings.getBoolean(SharedPreferencesUtils.COMMENT_TOOLBAR_HIDE_ON_CLICK, true),
                swapTaps = settings.getBoolean(SharedPreferencesUtils.SWAP_TAP_AND_LONG_COMMENTS, false),
                fewerButtonsFrom = settings.getInt(SharedPreferencesUtils.SHOW_FEWER_TOOLBAR_OPTIONS_THRESHOLD, 5),
                foldCompletely = settings.getBoolean(SharedPreferencesUtils.FULLY_COLLAPSE_COMMENT, false),
                alwaysCountReplies = settings.getBoolean(SharedPreferencesUtils.ALWAYS_SHOW_CHILD_COMMENT_COUNT, false),
                oneLine = settings.getBoolean(SharedPreferencesUtils.SHOW_ONLY_ONE_COMMENT_LEVEL_INDICATOR, false),
                dividers = hasDividers && !hasGaps,
                gaps = hasDividers && hasGaps,
            )
        }
    }
}
