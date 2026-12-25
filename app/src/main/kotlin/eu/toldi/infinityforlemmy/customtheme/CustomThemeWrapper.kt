package eu.toldi.infinityforlemmy.customtheme

import kotlin.reflect.KProperty1

/** The colours in which a screen shows itself. */
abstract class CustomThemeWrapper {
    companion object {
        const val LIGHT = 0
        const val DARK = 1
        const val AMOLED = 2
    }

    /** @param type [LIGHT], [DARK] or [AMOLED] */
    open fun setThemeType(type: Int) {}

    protected abstract fun get(color: KProperty1<CustomTheme, Int>): Int

    protected abstract fun isSet(choice: KProperty1<CustomTheme, Boolean>): Boolean

    val colorPrimary get() = get(CustomTheme::colorPrimary)
    val colorPrimaryDark get() = get(CustomTheme::colorPrimaryDark)
    val colorAccent get() = get(CustomTheme::colorAccent)
    val colorPrimaryLightTheme get() = get(CustomTheme::colorPrimaryLightTheme)
    val primaryTextColor get() = get(CustomTheme::primaryTextColor)
    val secondaryTextColor get() = get(CustomTheme::secondaryTextColor)
    val postTitleColor get() = get(CustomTheme::postTitleColor)
    val postContentColor get() = get(CustomTheme::postContentColor)
    val readPostTitleColor get() = get(CustomTheme::readPostTitleColor)
    val readPostContentColor get() = get(CustomTheme::readPostContentColor)
    val commentColor get() = get(CustomTheme::commentColor)
    val buttonTextColor get() = get(CustomTheme::buttonTextColor)
    val chipTextColor get() = get(CustomTheme::chipTextColor)
    val linkColor get() = get(CustomTheme::linkColor)
    val receivedMessageTextColor get() = get(CustomTheme::receivedMessageTextColor)
    val sentMessageTextColor get() = get(CustomTheme::sentMessageTextColor)
    val backgroundColor get() = get(CustomTheme::backgroundColor)
    val cardViewBackgroundColor get() = get(CustomTheme::cardViewBackgroundColor)
    val readPostCardViewBackgroundColor get() = get(CustomTheme::readPostCardViewBackgroundColor)
    val filledCardViewBackgroundColor get() = get(CustomTheme::filledCardViewBackgroundColor)
    val readPostFilledCardViewBackgroundColor get() = get(CustomTheme::readPostFilledCardViewBackgroundColor)
    val commentBackgroundColor get() = get(CustomTheme::commentBackgroundColor)
    val fullyCollapsedCommentBackgroundColor get() = get(CustomTheme::fullyCollapsedCommentBackgroundColor)
    val receivedMessageBackgroundColor get() = get(CustomTheme::receivedMessageBackgroundColor)
    val sentMessageBackgroundColor get() = get(CustomTheme::sentMessageBackgroundColor)
    val bottomAppBarBackgroundColor get() = get(CustomTheme::bottomAppBarBackgroundColor)
    val primaryIconColor get() = get(CustomTheme::primaryIconColor)
    val bottomAppBarIconColor get() = get(CustomTheme::bottomAppBarIconColor)
    val postIconAndInfoColor get() = get(CustomTheme::postIconAndInfoColor)
    val commentIconAndInfoColor get() = get(CustomTheme::commentIconAndInfoColor)
    val fabIconColor get() = get(CustomTheme::fabIconColor)
    val sendMessageIconColor get() = get(CustomTheme::sendMessageIconColor)
    val toolbarPrimaryTextAndIconColor get() = get(CustomTheme::toolbarPrimaryTextAndIconColor)
    val toolbarSecondaryTextColor get() = get(CustomTheme::toolbarSecondaryTextColor)
    val circularProgressBarBackground get() = get(CustomTheme::circularProgressBarBackground)
    val mediaIndicatorIconColor get() = get(CustomTheme::mediaIndicatorIconColor)
    val mediaIndicatorBackgroundColor get() = get(CustomTheme::mediaIndicatorBackgroundColor)
    val tabLayoutWithExpandedCollapsingToolbarTabBackground get() = get(CustomTheme::tabLayoutWithExpandedCollapsingToolbarTabBackground)
    val tabLayoutWithExpandedCollapsingToolbarTextColor get() = get(CustomTheme::tabLayoutWithExpandedCollapsingToolbarTextColor)
    val tabLayoutWithExpandedCollapsingToolbarTabIndicator get() = get(CustomTheme::tabLayoutWithExpandedCollapsingToolbarTabIndicator)
    val tabLayoutWithCollapsedCollapsingToolbarTabBackground get() = get(CustomTheme::tabLayoutWithCollapsedCollapsingToolbarTabBackground)
    val tabLayoutWithCollapsedCollapsingToolbarTextColor get() = get(CustomTheme::tabLayoutWithCollapsedCollapsingToolbarTextColor)
    val tabLayoutWithCollapsedCollapsingToolbarTabIndicator get() = get(CustomTheme::tabLayoutWithCollapsedCollapsingToolbarTabIndicator)
    val upvoted get() = get(CustomTheme::upvoted)
    val downvoted get() = get(CustomTheme::downvoted)
    val postTypeBackgroundColor get() = get(CustomTheme::postTypeBackgroundColor)
    val postTypeTextColor get() = get(CustomTheme::postTypeTextColor)
    val nsfwBackgroundColor get() = get(CustomTheme::nsfwBackgroundColor)
    val nsfwTextColor get() = get(CustomTheme::nsfwTextColor)
    val lockedIconTint get() = get(CustomTheme::lockedIconTint)
    val upvoteRatioIconTint get() = get(CustomTheme::upvoteRatioIconTint)
    val stickiedPostIconTint get() = get(CustomTheme::stickiedPostIconTint)
    val noPreviewPostTypeIconTint get() = get(CustomTheme::noPreviewPostTypeIconTint)
    val subscribed get() = get(CustomTheme::subscribed)
    val unsubscribed get() = get(CustomTheme::unsubscribed)
    val username get() = get(CustomTheme::username)
    val subreddit get() = get(CustomTheme::subreddit)
    val submitter get() = get(CustomTheme::submitter)
    val moderator get() = get(CustomTheme::moderator)
    val admin get() = get(CustomTheme::admin)
    val currentUser get() = get(CustomTheme::currentUser)
    val singleCommentThreadBackgroundColor get() = get(CustomTheme::singleCommentThreadBackgroundColor)
    val unreadMessageBackgroundColor get() = get(CustomTheme::unreadMessageBackgroundColor)
    val dividerColor get() = get(CustomTheme::dividerColor)
    val noPreviewPostTypeBackgroundColor get() = get(CustomTheme::noPreviewPostTypeBackgroundColor)
    val voteAndReplyUnavailableButtonColor get() = get(CustomTheme::voteAndReplyUnavailableButtonColor)
    val commentVerticalBarColor1 get() = get(CustomTheme::commentVerticalBarColor1)
    val commentVerticalBarColor2 get() = get(CustomTheme::commentVerticalBarColor2)
    val commentVerticalBarColor3 get() = get(CustomTheme::commentVerticalBarColor3)
    val commentVerticalBarColor4 get() = get(CustomTheme::commentVerticalBarColor4)
    val commentVerticalBarColor5 get() = get(CustomTheme::commentVerticalBarColor5)
    val commentVerticalBarColor6 get() = get(CustomTheme::commentVerticalBarColor6)
    val commentVerticalBarColor7 get() = get(CustomTheme::commentVerticalBarColor7)
    val navBarColor get() = get(CustomTheme::navBarColor)
    val isLightStatusBar get() = isSet(CustomTheme::isLightStatusBar)
    val isLightNavBar get() = isSet(CustomTheme::isLightNavBar)
    val isChangeStatusBarIconColorAfterToolbarCollapsedInImmersiveInterface
        get() = isSet(CustomTheme::isChangeStatusBarIconColorAfterToolbarCollapsedInImmersiveInterface)
}
