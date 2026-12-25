package eu.toldi.infinityforlemmy.post

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils

/**
 * The settings that shape posts, as they were at one moment. A list reads them again whenever it becomes visible and compares
 * them with those it was built with.
 */
data class PostSettings(
    val layout: Int,
    val linkLayout: Int,
    val columns: Int,
    val blurNsfw: Boolean,
    val showNsfwInNsfwCommunities: Boolean,
    val voteButtonsOnTheRight: Boolean,
    val elapsedTime: Boolean,
    val timeFormat: String,
    val absoluteVotes: Boolean,
    val hideVotes: Boolean,
    val hideDownvotes: Boolean,
    val separateVotes: Boolean,
    val hideComments: Boolean,
    val hideType: Boolean,
    /** Whether to leave out how many of the votes are upvotes. */
    val hideRatio: Boolean,
    val hideInstances: Boolean,
    val hideText: Boolean,
    val displayNames: Boolean,
    val marksNewAccounts: Boolean,
    val fixedHeight: Boolean,
    val maxResolution: Int,
    val compactDividers: Boolean,
    val compactThumbnailOnTheLeft: Boolean,
    /** In dp, or 0 for none. */
    val compactThumbnailSize: Int,
    val compactButtonsHidden: Boolean,
    val compactLongPressHidesButtons: Boolean,
    val galleryClickOpensMedia: Boolean,
    val dataSaving: Boolean,
    val disablePreviews: Boolean,
    val disableVideoPreviews: Boolean,
    val autoplay: Boolean,
    val autoplayNsfw: Boolean,
    val autoplayVisibleArea: Double,
    val muteAutoplay: Boolean,
    val muteNsfw: Boolean,
    val rememberMuting: Boolean,
    val legacyVideoControls: Boolean,
    val easierFullScreen: Boolean,
    val markAsReadOnScroll: Boolean,
) {
    fun withoutAutoplay() = copy(autoplay = false)

    companion object {
        /** @param account the full name of the current account, null while signed out */
        @JvmStatic
        fun forList(
            context: Context, feed: PostFeed, account: String?, settings: SharedPreferences, layouts: SharedPreferences,
            nsfwSettings: SharedPreferences, history: SharedPreferences, currentAccount: SharedPreferences,
        ): PostSettings {
            val layout = layouts.getInt(feed.layoutKey(), settings.getString(SharedPreferencesUtils.DEFAULT_POST_LAYOUT_KEY, "0")!!.toInt())
            return read(context, layout, account, settings, nsfwSettings, history, currentAccount)
        }

        /** For a post on its own screen, for which some things are set separately. */
        @JvmStatic
        fun forScreen(
            context: Context, account: String?, settings: SharedPreferences, screenSettings: SharedPreferences,
            nsfwSettings: SharedPreferences, history: SharedPreferences, currentAccount: SharedPreferences,
        ): PostSettings {
            val read = read(context, SharedPreferencesUtils.POST_LAYOUT_CARD, account, settings, nsfwSettings, history, currentAccount)
            return read.copy(
                hideVotes = screenSettings.getBoolean(SharedPreferencesUtils.HIDE_THE_NUMBER_OF_VOTES, false),
                separateVotes = screenSettings.getBoolean(SharedPreferencesUtils.POST_DETAIL_SEPARATE_UP_AND_DOWN_VOTES, false)
                        && !read.hideDownvotes,
                hideComments = screenSettings.getBoolean(SharedPreferencesUtils.HIDE_THE_NUMBER_OF_COMMENTS, false),
                hideType = screenSettings.getBoolean(SharedPreferencesUtils.HIDE_POST_TYPE, false),
                hideRatio = screenSettings.getBoolean(SharedPreferencesUtils.HIDE_UPVOTE_RATIO, false),
                hideInstances = screenSettings.getBoolean(SharedPreferencesUtils.HIDE_SUBREDDIT_AND_USER_PREFIX, false),
                displayNames = screenSettings.getBoolean(SharedPreferencesUtils.POST_DETAIL_DISPLAY_NAME_INSTEAD_OF_USERNAME, true),
                fixedHeight = false,
            )
        }

        /** For the viewer of pictures and videos, which has a post's buttons. */
        fun forViewer(
            context: Context, account: String?, settings: SharedPreferences, nsfwSettings: SharedPreferences,
            history: SharedPreferences, currentAccount: SharedPreferences,
        ) = read(context, SharedPreferencesUtils.POST_LAYOUT_CARD, account, settings, nsfwSettings, history, currentAccount)

        private fun read(
            context: Context, layout: Int, account: String?, settings: SharedPreferences, nsfwSettings: SharedPreferences,
            history: SharedPreferences, currentAccount: SharedPreferences,
        ): PostSettings {
            val owner = account.orEmpty()
            val network = Utils.getConnectedNetwork(context)
            val hideDownvotes = !currentAccount.getBoolean(SharedPreferencesUtils.CAN_DOWNVOTE, true)
            return PostSettings(
                layout = layout,
                linkLayout = settings.getString(SharedPreferencesUtils.DEFAULT_LINK_POST_LAYOUT_KEY, "-1")!!.toInt(),
                columns = readColumns(context, settings, layout),
                blurNsfw = nsfwSettings.getBoolean(owner + SharedPreferencesUtils.BLUR_NSFW_BASE, true),
                showNsfwInNsfwCommunities = nsfwSettings.getBoolean(owner + SharedPreferencesUtils.DO_NOT_BLUR_NSFW_IN_NSFW_SUBREDDITS, false),
                voteButtonsOnTheRight = settings.getBoolean(SharedPreferencesUtils.VOTE_BUTTONS_ON_THE_RIGHT_KEY, false),
                elapsedTime = settings.getBoolean(SharedPreferencesUtils.SHOW_ELAPSED_TIME_KEY, false),
                timeFormat = settings.getString(SharedPreferencesUtils.TIME_FORMAT_KEY, SharedPreferencesUtils.TIME_FORMAT_DEFAULT_VALUE)!!,
                absoluteVotes = settings.getBoolean(SharedPreferencesUtils.SHOW_ABSOLUTE_NUMBER_OF_VOTES, true),
                hideVotes = settings.getBoolean(SharedPreferencesUtils.HIDE_THE_NUMBER_OF_VOTES, false),
                hideDownvotes = hideDownvotes,
                separateVotes = settings.getBoolean(SharedPreferencesUtils.POST_SEPARATE_UP_AND_DOWN_VOTES, false) && !hideDownvotes,
                hideComments = settings.getBoolean(SharedPreferencesUtils.HIDE_THE_NUMBER_OF_COMMENTS, false),
                hideType = settings.getBoolean(SharedPreferencesUtils.HIDE_POST_TYPE, false),
                hideRatio = true,
                hideInstances = settings.getBoolean(SharedPreferencesUtils.HIDE_SUBREDDIT_AND_USER_PREFIX, false),
                hideText = settings.getBoolean(SharedPreferencesUtils.HIDE_TEXT_POST_CONTENT, false),
                displayNames = settings.getBoolean(SharedPreferencesUtils.POST_DISPLAY_NAME_INSTEAD_OF_USERNAME, true),
                marksNewAccounts = settings.getBoolean(SharedPreferencesUtils.MARK_NEW_ACCOUNTS, true),
                fixedHeight = settings.getBoolean(SharedPreferencesUtils.FIXED_HEIGHT_PREVIEW_IN_CARD, false),
                maxResolution = settings.getString(SharedPreferencesUtils.POST_FEED_MAX_RESOLUTION, null)?.toIntOrNull() ?: 5_000_000,
                compactDividers = settings.getBoolean(SharedPreferencesUtils.SHOW_DIVIDER_IN_COMPACT_LAYOUT, true),
                compactThumbnailOnTheLeft = settings.getBoolean(SharedPreferencesUtils.SHOW_THUMBNAIL_ON_THE_LEFT_IN_COMPACT_LAYOUT, false),
                compactThumbnailSize = settings.getString(SharedPreferencesUtils.COMPACT_THUMBNAIL_SIZE,
                    SharedPreferencesUtils.COMPACT_THUMBNAIL_SIZE_DEFAULT_VALUE)!!.toInt(),
                compactButtonsHidden = settings.getBoolean(SharedPreferencesUtils.POST_COMPACT_LAYOUT_TOOLBAR_HIDDEN_BY_DEFAULT, false),
                compactLongPressHidesButtons = settings.getBoolean(SharedPreferencesUtils.LONG_PRESS_TO_HIDE_TOOLBAR_IN_COMPACT_LAYOUT, false),
                galleryClickOpensMedia = settings.getBoolean(SharedPreferencesUtils.CLICK_TO_SHOW_MEDIA_IN_GALLERY_LAYOUT, false),
                dataSaving = SharedPreferencesUtils.isSavingData(context, settings),
                disablePreviews = settings.getBoolean(SharedPreferencesUtils.DISABLE_IMAGE_PREVIEW, false),
                disableVideoPreviews = settings.getBoolean(SharedPreferencesUtils.ONLY_DISABLE_PREVIEW_IN_VIDEO_AND_GIF_POSTS, false),
                autoplay = when (settings.getString(SharedPreferencesUtils.VIDEO_AUTOPLAY, SharedPreferencesUtils.VIDEO_AUTOPLAY_VALUE_NEVER)) {
                    SharedPreferencesUtils.VIDEO_AUTOPLAY_VALUE_ALWAYS_ON -> true
                    SharedPreferencesUtils.VIDEO_AUTOPLAY_VALUE_ON_WIFI -> network == Utils.NETWORK_TYPE_WIFI
                    else -> false
                },
                autoplayNsfw = settings.getBoolean(SharedPreferencesUtils.AUTOPLAY_NSFW_VIDEOS, true),
                autoplayVisibleArea = if (isPortrait(context)) {
                    settings.getInt(SharedPreferencesUtils.START_AUTOPLAY_VISIBLE_AREA_OFFSET_PORTRAIT, 75) / 100.0
                } else {
                    settings.getInt(SharedPreferencesUtils.START_AUTOPLAY_VISIBLE_AREA_OFFSET_LANDSCAPE, 50) / 100.0
                },
                muteAutoplay = settings.getBoolean(SharedPreferencesUtils.MUTE_AUTOPLAYING_VIDEOS, true),
                muteNsfw = settings.getBoolean(SharedPreferencesUtils.MUTE_NSFW_VIDEO, false),
                rememberMuting = settings.getBoolean(SharedPreferencesUtils.REMEMBER_MUTING_OPTION_IN_POST_FEED, false),
                legacyVideoControls = settings.getBoolean(SharedPreferencesUtils.LEGACY_AUTOPLAY_VIDEO_CONTROLLER_UI, false),
                easierFullScreen = settings.getBoolean(SharedPreferencesUtils.EASIER_TO_WATCH_IN_FULL_SCREEN, true),
                markAsReadOnScroll = history.getBoolean(owner + SharedPreferencesUtils.MARK_POSTS_AS_READ_ON_SCROLL_BASE, false),
            )
        }

        private fun isPortrait(context: Context) =
            context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT

        private fun readColumns(context: Context, settings: SharedPreferences, layout: Int): Int {
            val portrait = isPortrait(context)
            val tablet = context.resources.getBoolean(R.bool.isTablet)
            val key = when (layout) {
                SharedPreferencesUtils.POST_LAYOUT_CARD_2 ->
                    if (portrait) SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT_CARD_LAYOUT_2
                    else SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE_CARD_LAYOUT_2
                SharedPreferencesUtils.POST_LAYOUT_COMPACT ->
                    if (portrait) SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT_COMPACT_LAYOUT
                    else SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE_COMPACT_LAYOUT
                SharedPreferencesUtils.POST_LAYOUT_GALLERY ->
                    if (portrait) SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT_GALLERY_LAYOUT
                    else SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE_GALLERY_LAYOUT
                else -> if (tablet && settings.getBoolean(SharedPreferencesUtils.ENABLE_FOLD_SUPPORT, false)) {
                    if (portrait) SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT_UNFOLDED
                    else SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE_UNFOLDED
                } else {
                    if (portrait) SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_PORTRAIT
                    else SharedPreferencesUtils.NUMBER_OF_COLUMNS_IN_POST_FEED_LANDSCAPE
                }
            }
            val isCard = layout == SharedPreferencesUtils.POST_LAYOUT_CARD || layout == SharedPreferencesUtils.POST_LAYOUT_CARD_3
            val single = portrait && layout != SharedPreferencesUtils.POST_LAYOUT_GALLERY && !(tablet && isCard)
            return settings.getString(key, null)?.toIntOrNull() ?: if (single) 1 else 2
        }
    }
}
