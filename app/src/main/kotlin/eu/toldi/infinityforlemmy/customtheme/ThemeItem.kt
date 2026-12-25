package eu.toldi.infinityforlemmy.customtheme

import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import kotlin.reflect.KMutableProperty1

/** Something that a theme decides, with the [title] and the [explanation] (0 for none) that the editor shows. */
class ThemeItem<T>(val field: KMutableProperty1<CustomTheme, T>, @StringRes val title: Int, @StringRes val explanation: Int = 0) {
    fun copy(from: CustomTheme, to: CustomTheme) = field.set(to, field.get(from))

    fun isSame(one: CustomTheme, other: CustomTheme) = field.get(one) == field.get(other)

    companion object {
        /** When the app uses the theme: one for each type of [CustomThemeWrapper]. */
        @JvmField
        val USES = listOf(
            ThemeItem(CustomTheme::isLightTheme, R.string.theme_item_is_light_theme),
            ThemeItem(CustomTheme::isDarkTheme, R.string.theme_item_is_dark_theme),
            ThemeItem(CustomTheme::isAmoledTheme, R.string.theme_item_is_amoled_theme),
        )

        @JvmField
        val COLORS = listOf(
            ThemeItem(CustomTheme::colorPrimary, R.string.theme_item_color_primary, R.string.theme_item_color_primary_detail),
            ThemeItem(CustomTheme::colorPrimaryDark, R.string.theme_item_color_primary_dark, R.string.theme_item_color_primary_dark_detail),
            ThemeItem(CustomTheme::colorAccent, R.string.theme_item_color_accent, R.string.theme_item_color_accent_detail),
            ThemeItem(CustomTheme::colorPrimaryLightTheme,
                R.string.theme_item_color_primary_light_theme, R.string.theme_item_color_primary_light_theme_detail),
            ThemeItem(CustomTheme::primaryTextColor, R.string.theme_item_primary_text_color, R.string.theme_item_primary_text_color_detail),
            ThemeItem(CustomTheme::secondaryTextColor,
                R.string.theme_item_secondary_text_color, R.string.theme_item_secondary_text_color_detail),
            ThemeItem(CustomTheme::postTitleColor, R.string.theme_item_post_title_color, R.string.theme_item_post_title_color_detail),
            ThemeItem(CustomTheme::postContentColor, R.string.theme_item_post_content_color, R.string.theme_item_post_content_color_detail),
            ThemeItem(CustomTheme::readPostTitleColor,
                R.string.theme_item_read_post_title_color, R.string.theme_item_read_post_title_color_detail),
            ThemeItem(CustomTheme::readPostContentColor,
                R.string.theme_item_read_post_content_color, R.string.theme_item_read_post_content_color_detail),
            ThemeItem(CustomTheme::commentColor, R.string.theme_item_comment_color, R.string.theme_item_comment_color_detail),
            ThemeItem(CustomTheme::buttonTextColor, R.string.theme_item_button_text_color, R.string.theme_item_button_text_color_detail),
            ThemeItem(CustomTheme::chipTextColor, R.string.theme_item_chip_text_color, R.string.theme_item_chip_text_color_detail),
            ThemeItem(CustomTheme::linkColor, R.string.theme_item_link_color, R.string.theme_item_link_color_detail),
            ThemeItem(CustomTheme::receivedMessageTextColor,
                R.string.theme_item_received_message_text_color, R.string.theme_item_received_message_text_color_detail),
            ThemeItem(CustomTheme::sentMessageTextColor,
                R.string.theme_item_sent_message_text_color, R.string.theme_item_sent_message_text_color_detail),
            ThemeItem(CustomTheme::backgroundColor, R.string.theme_item_background_color, R.string.theme_item_background_color_detail),
            ThemeItem(CustomTheme::cardViewBackgroundColor,
                R.string.theme_item_card_view_background_color, R.string.theme_item_card_view_background_color_detail),
            ThemeItem(CustomTheme::readPostCardViewBackgroundColor,
                R.string.theme_item_read_post_card_view_background_color, R.string.theme_item_read_post_card_view_background_color_detail),
            ThemeItem(CustomTheme::filledCardViewBackgroundColor,
                R.string.theme_item_filled_card_view_background_color, R.string.theme_item_filled_card_view_background_color_detail),
            ThemeItem(CustomTheme::readPostFilledCardViewBackgroundColor,
                R.string.theme_item_read_post_filled_card_view_background_color,
                R.string.theme_item_read_post_filled_card_view_background_color_detail),
            ThemeItem(CustomTheme::commentBackgroundColor,
                R.string.theme_item_comment_background_color, R.string.theme_item_comment_background_color_detail),
            ThemeItem(CustomTheme::fullyCollapsedCommentBackgroundColor,
                R.string.theme_item_fully_collapsed_comment_background_color,
                R.string.theme_item_fully_collapsed_comment_background_color_detail),
            ThemeItem(CustomTheme::receivedMessageBackgroundColor,
                R.string.theme_item_received_message_background_color, R.string.theme_item_received_message_background_color_detail),
            ThemeItem(CustomTheme::sentMessageBackgroundColor,
                R.string.theme_item_sent_message_background_color, R.string.theme_item_sent_message_background_color_detail),
            ThemeItem(CustomTheme::bottomAppBarBackgroundColor,
                R.string.theme_item_bottom_app_bar_background_color, R.string.theme_item_bottom_app_bar_background_color_detail),
            ThemeItem(CustomTheme::primaryIconColor, R.string.theme_item_primary_icon_color, R.string.theme_item_primary_icon_color_detail),
            ThemeItem(CustomTheme::bottomAppBarIconColor,
                R.string.theme_item_bottom_app_bar_icon_color, R.string.theme_item_bottom_app_bar_icon_color_detail),
            ThemeItem(CustomTheme::postIconAndInfoColor,
                R.string.theme_item_post_icon_and_info_color, R.string.theme_item_post_icon_and_info_color_detail),
            ThemeItem(CustomTheme::commentIconAndInfoColor,
                R.string.theme_item_comment_icon_and_info_color, R.string.theme_item_comment_icon_and_info_color_detail),
            ThemeItem(CustomTheme::fabIconColor, R.string.theme_item_fab_icon_color, R.string.theme_item_fab_icon_color_detail),
            ThemeItem(CustomTheme::sendMessageIconColor,
                R.string.theme_item_send_message_icon_color, R.string.theme_item_send_message_icon_color_detail),
            ThemeItem(CustomTheme::toolbarPrimaryTextAndIconColor,
                R.string.theme_item_toolbar_primary_text_and_icon_color, R.string.theme_item_toolbar_primary_text_and_icon_color_detail),
            ThemeItem(CustomTheme::toolbarSecondaryTextColor,
                R.string.theme_item_toolbar_secondary_text_color, R.string.theme_item_toolbar_secondary_text_color_detail),
            ThemeItem(CustomTheme::circularProgressBarBackground,
                R.string.theme_item_circular_progress_bar_background_color,
                R.string.theme_item_circular_progress_bar_background_color_detail),
            ThemeItem(CustomTheme::mediaIndicatorIconColor,
                R.string.theme_item_media_indicator_icon_color, R.string.theme_item_media_indicator_icon_color_detail),
            ThemeItem(CustomTheme::mediaIndicatorBackgroundColor,
                R.string.theme_item_media_indicator_background_color, R.string.theme_item_media_indicator_background_color_detail),
            ThemeItem(CustomTheme::tabLayoutWithExpandedCollapsingToolbarTabBackground,
                R.string.theme_item_tab_layout_with_expanded_collapsing_toolbar_tab_background,
                R.string.theme_item_tab_layout_with_expanded_collapsing_toolbar_tab_background_detail),
            ThemeItem(CustomTheme::tabLayoutWithExpandedCollapsingToolbarTextColor,
                R.string.theme_item_tab_layout_with_expanded_collapsing_toolbar_text_color,
                R.string.theme_item_tab_layout_with_expanded_collapsing_toolbar_text_color_detail),
            ThemeItem(CustomTheme::tabLayoutWithExpandedCollapsingToolbarTabIndicator,
                R.string.theme_item_tab_layout_with_expanded_collapsing_toolbar_tab_indicator,
                R.string.theme_item_tab_layout_with_expanded_collapsing_toolbar_tab_indicator_detail),
            ThemeItem(CustomTheme::tabLayoutWithCollapsedCollapsingToolbarTabBackground,
                R.string.theme_item_tab_layout_with_collapsed_collapsing_toolbar_tab_background,
                R.string.theme_item_tab_layout_with_collapsed_collapsing_toolbar_tab_background_detail),
            ThemeItem(CustomTheme::tabLayoutWithCollapsedCollapsingToolbarTextColor,
                R.string.theme_item_tab_layout_with_collapsed_collapsing_toolbar_text_color,
                R.string.theme_item_tab_layout_with_collapsed_collapsing_toolbar_text_color_detail),
            ThemeItem(CustomTheme::tabLayoutWithCollapsedCollapsingToolbarTabIndicator,
                R.string.theme_item_tab_layout_with_collapsed_collapsing_toolbar_tab_indicator,
                R.string.theme_item_tab_layout_with_collapsed_collapsing_toolbar_tab_indicator_detail),
            ThemeItem(CustomTheme::upvoted, R.string.theme_item_upvoted_color, R.string.theme_item_upvoted_color_detail),
            ThemeItem(CustomTheme::downvoted, R.string.theme_item_downvoted_color, R.string.theme_item_downvoted_color_detail),
            ThemeItem(CustomTheme::postTypeBackgroundColor,
                R.string.theme_item_post_type_background_color, R.string.theme_item_post_type_background_color_detail),
            ThemeItem(CustomTheme::postTypeTextColor,
                R.string.theme_item_post_type_text_color, R.string.theme_item_post_type_text_color_detail),
            ThemeItem(CustomTheme::nsfwBackgroundColor,
                R.string.theme_item_nsfw_background_color, R.string.theme_item_nsfw_background_color_detail),
            ThemeItem(CustomTheme::nsfwTextColor, R.string.theme_item_nsfw_text_color, R.string.theme_item_nsfw_text_color_detail),
            ThemeItem(CustomTheme::lockedIconTint, R.string.theme_item_locked_icon_tint, R.string.theme_item_locked_icon_tint_detail),
            ThemeItem(CustomTheme::upvoteRatioIconTint,
                R.string.theme_item_upvote_ratio_icon_tint, R.string.theme_item_upvote_ratio_icon_tint_detail),
            ThemeItem(CustomTheme::stickiedPostIconTint,
                R.string.theme_item_stickied_post_icon_tint, R.string.theme_item_stickied_post_icon_tint_detail),
            ThemeItem(CustomTheme::noPreviewPostTypeIconTint,
                R.string.theme_item_no_preview_post_type_icon_tint, R.string.theme_item_no_preview_post_type_icon_tint_detail),
            ThemeItem(CustomTheme::subscribed, R.string.theme_item_subscribed_color, R.string.theme_item_subscribed_color_detail),
            ThemeItem(CustomTheme::unsubscribed, R.string.theme_item_unsubscribed_color, R.string.theme_item_unsubscribed_color_detail),
            ThemeItem(CustomTheme::username, R.string.theme_item_username_color, R.string.theme_item_username_color_detail),
            ThemeItem(CustomTheme::subreddit, R.string.theme_item_community_color, R.string.theme_item_community_color_detail),
            ThemeItem(CustomTheme::submitter, R.string.theme_item_submitter_color, R.string.theme_item_submitter_color_detail),
            ThemeItem(CustomTheme::moderator, R.string.theme_item_moderator_color, R.string.theme_item_moderator_color_detail),
            ThemeItem(CustomTheme::admin, R.string.theme_item_admin_color, R.string.theme_item_admin_color_detail),
            ThemeItem(CustomTheme::currentUser, R.string.theme_item_current_user_color, R.string.theme_item_current_user_color_detail),
            ThemeItem(CustomTheme::singleCommentThreadBackgroundColor,
                R.string.theme_item_single_comment_thread_background_color,
                R.string.theme_item_single_comment_thread_background_color_detail),
            ThemeItem(CustomTheme::unreadMessageBackgroundColor,
                R.string.theme_item_unread_message_background_color, R.string.theme_item_unread_message_background_color_detail),
            ThemeItem(CustomTheme::dividerColor, R.string.theme_item_divider_color, R.string.theme_item_divider_color_detail),
            ThemeItem(CustomTheme::noPreviewPostTypeBackgroundColor,
                R.string.theme_item_no_preview_post_type_background_color,
                R.string.theme_item_no_preview_post_type_background_color_detail),
            ThemeItem(CustomTheme::voteAndReplyUnavailableButtonColor,
                R.string.theme_item_vote_and_reply_unavailable_button_color,
                R.string.theme_item_vote_and_reply_unavailable_button_color_detail),
            ThemeItem(CustomTheme::commentVerticalBarColor1,
                R.string.theme_item_comment_vertical_bar_color_1, R.string.theme_item_comment_vertical_bar_color_1_detail),
            ThemeItem(CustomTheme::commentVerticalBarColor2,
                R.string.theme_item_comment_vertical_bar_color_2, R.string.theme_item_comment_vertical_bar_color_2_detail),
            ThemeItem(CustomTheme::commentVerticalBarColor3,
                R.string.theme_item_comment_vertical_bar_color_3, R.string.theme_item_comment_vertical_bar_color_3_detail),
            ThemeItem(CustomTheme::commentVerticalBarColor4,
                R.string.theme_item_comment_vertical_bar_color_4, R.string.theme_item_comment_vertical_bar_color_4_detail),
            ThemeItem(CustomTheme::commentVerticalBarColor5,
                R.string.theme_item_comment_vertical_bar_color_5, R.string.theme_item_comment_vertical_bar_color_5_detail),
            ThemeItem(CustomTheme::commentVerticalBarColor6,
                R.string.theme_item_comment_vertical_bar_color_6, R.string.theme_item_comment_vertical_bar_color_6_detail),
            ThemeItem(CustomTheme::commentVerticalBarColor7,
                R.string.theme_item_comment_vertical_bar_color_7, R.string.theme_item_comment_vertical_bar_color_7_detail),
            ThemeItem(CustomTheme::navBarColor, R.string.theme_item_nav_bar_color, R.string.theme_item_nav_bar_color_detail),
        )

        /** What the bars of the system look like. */
        @JvmField
        val BARS = listOf(
            ThemeItem(CustomTheme::isLightStatusBar, R.string.theme_item_light_status_bar),
            ThemeItem(CustomTheme::isLightNavBar, R.string.theme_item_light_nav_bar, R.string.theme_item_available_on_android_8),
            ThemeItem(CustomTheme::isChangeStatusBarIconColorAfterToolbarCollapsedInImmersiveInterface,
                R.string.theme_item_change_status_bar_icon_color_after_toolbar_collapsed_in_immersive_interface,
                R.string.theme_item_available_on_android_8),
        )

        /** Everything that can be seen of a theme. */
        val LOOK: List<ThemeItem<*>> = COLORS + BARS
    }
}

fun CustomTheme.copy() = CustomTheme(name).also { copy -> (ThemeItem.USES + ThemeItem.LOOK).forEach { it.copy(this, copy) } }

fun CustomTheme.looksLike(other: CustomTheme) = ThemeItem.LOOK.all { it.isSame(this, other) }
