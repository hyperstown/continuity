package eu.toldi.infinityforlemmy.navigation

import android.content.SharedPreferences
import eu.toldi.infinityforlemmy.navigation.FeedAction.*

/**
 * What the user put on the bottom bar and the round button. The main page and the other pages have settings of their
 * own, and so has the app without an account.
 */
class NavigationSettings(
    private val preferences: SharedPreferences,
    isMainPage: Boolean,
    private val isSignedIn: Boolean
) {
    private val prefix = (if (isSignedIn) "" else "-") + (if (isMainPage) "main_activity" else "other_activities") + "_bottom_app_bar_"
    private val barActions = if (isMainPage) MAIN_PAGE else OTHER_PAGES
    private val barDefaults = (if (isMainPage) listOf(SUBSCRIPTIONS, GROUPS) else listOf(HOME, SUBSCRIPTIONS)) + when {
        isSignedIn -> listOf(INBOX, PROFILE)
        isMainPage -> listOf(REFRESH, SORT)
        else -> listOf(GROUPS, REFRESH)
    }

    /** How many buttons the bar has: two or four. */
    var barSize: Int
        get() = if (preferences.getInt(prefix + "option_count", 4) == 2) 2 else 4
        set(value) = preferences.edit().putInt(prefix + "option_count", value).apply()

    val bar: List<FeedAction>
        get() = List(barSize, ::getBarAction)

    val barChoices: List<FeedAction>
        get() = barActions.filterNotNull().filter(::isAvailable)

    var button: FeedAction
        get() = read("fab", BUTTON, if (isSignedIn) SUBMIT else FILTER)
        set(action) = write("fab", BUTTON, action)

    val buttonChoices: List<FeedAction>
        get() = menu(isSignedIn)

    fun getBarAction(position: Int): FeedAction = read("option_${position + 1}", barActions, barDefaults[position])

    fun setBarAction(position: Int, action: FeedAction) = write("option_${position + 1}", barActions, action)

    private fun isAvailable(action: FeedAction) = isSignedIn || !action.needsAccount

    private fun read(key: String, actions: List<FeedAction?>, default: FeedAction): FeedAction =
        actions.getOrNull(preferences.getInt(prefix + key, -1))?.takeIf(::isAvailable) ?: default

    private fun write(key: String, actions: List<FeedAction?>, action: FeedAction) =
        preferences.edit().putInt(prefix + key, actions.indexOf(action)).apply()

    companion object {
        // The settings hold positions in these lists, so new actions go to the end. Null was the list of gilded posts.
        private val MAIN_PAGE = listOf(SUBSCRIPTIONS, GROUPS, INBOX, PROFILE, SUBMIT, REFRESH, SORT, LAYOUT, SEARCH,
            GO_TO_COMMUNITY, GO_TO_USER, RANDOM, HIDE_READ, FILTER, UPVOTED, DOWNVOTED, HIDDEN, SAVED, null, TOP)
        private val OTHER_PAGES = listOf(HOME, SUBSCRIPTIONS, INBOX, PROFILE, GROUPS, SUBMIT, REFRESH, SORT, LAYOUT, SEARCH,
            GO_TO_COMMUNITY, GO_TO_USER, RANDOM, HIDE_READ, FILTER, UPVOTED, DOWNVOTED, HIDDEN, SAVED, null, TOP)
        private val BUTTON = listOf(SUBMIT, REFRESH, SORT, LAYOUT, SEARCH, GO_TO_COMMUNITY, GO_TO_USER, RANDOM, HIDE_READ,
            FILTER, TOP)

        /** What the button can do, and what the menu offers that a long press on it opens. */
        @JvmStatic
        fun menu(isSignedIn: Boolean): List<FeedAction> = BUTTON.filter { isSignedIn || !it.needsAccount }
    }
}
