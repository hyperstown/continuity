package eu.toldi.infinityforlemmy.navigation

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.groups.CommunityGroup
import eu.toldi.infinityforlemmy.navigation.HomeTabKind.*
import eu.toldi.infinityforlemmy.post.PostFeed
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData
import eu.toldi.infinityforlemmy.user.NameSettings
import java.util.UUID

/** What a tab of the main page can show. */
enum class HomeTabKind(@StringRes val title: Int, val needsAccount: Boolean = false) {
    SUBSCRIBED(R.string.subscribed_feed),
    LOCAL(R.string.local),
    ALL(R.string.all),
    MODERATED(R.string.moderated, needsAccount = true),
    COMMUNITY(R.string.community),
    GROUP(R.string.multi_reddit),
    PERSON(R.string.user),
    UPVOTED(R.string.upvoted, needsAccount = true),
    DOWNVOTED(R.string.downvoted, needsAccount = true),
    HIDDEN(R.string.hidden, needsAccount = true),
    SAVED(R.string.saved, needsAccount = true);

    /** Whether the user has to choose one of many. */
    val needsName get() = this == COMMUNITY || this == GROUP || this == PERSON
}

/** A tab of the main page. */
data class HomeTab(
    /** Belongs to the content, so that a tab keeps its posts when tabs before it come or go. */
    val id: Long,
    val title: String,
    val feed: PostFeed
) {
    constructor(section: String, title: String, feed: PostFeed) : this(
        UUID.nameUUIDFromBytes("$section\n${feed.kind}\n${feed.name}\n${feed.list}".toByteArray()).mostSignificantBits, title, feed)
}

/** Which tabs the main page has. Every account has settings of its own, and so has the app without an account. */
class HomeTabSettings(private val preferences: SharedPreferences, private val accountName: String?) {
    private val prefix = accountName.orEmpty() + "_main_page_"

    val showNamesKey = prefix + "show_tab_names"
    val showNames get() = preferences.getBoolean(showNamesKey, true)

    /** Settings for a tab of every favorite group, group, favorite community and community. */
    val showFavoriteGroupsKey = prefix + "show_favorite_multireddits"
    val showGroupsKey = prefix + "show_multireddits"
    val showFavoriteCommunitiesKey = prefix + "show_favorite_subscribed_subreddits"
    val showCommunitiesKey = prefix + "show_subscribed_subreddits"

    /** The first tabs, which the user sets up one by one. */
    val chosen = List(MAX_COUNT) { ChosenTab(it) }

    /** How many of [chosen] there are on the page. */
    var count: Int
        get() = preferences.getInt(prefix + "tab_count", MAX_COUNT).coerceIn(1, MAX_COUNT)
        set(value) = preferences.edit().putInt(prefix + "tab_count", value).apply()

    val kinds: List<HomeTabKind> get() = HomeTabKind.entries.filter { accountName != null || !it.needsAccount }

    inner class ChosenTab(private val position: Int) {
        private val key = "${prefix}tab_${position + 1}_"
        val titleKey = key + "title"

        var kind: HomeTabKind
            get() = STORED_KINDS.getOrNull(preferences.getInt(key + "post_type", -1))?.takeIf { it in kinds } ?: DEFAULTS[position]
            set(value) {
                if (value != kind) {
                    preferences.edit().putInt(key + "post_type", STORED_KINDS.indexOf(value)).remove(key + "name").apply()
                }
            }

        /** The full name of the community or person, or the id of the group; empty until the user has chosen one. */
        var name: String
            get() = preferences.getString(key + "name", null).orEmpty()
            set(value) = preferences.edit().putString(key + "name", value).apply()

        /** What the user calls the tab, or else what it shows. */
        fun getTitle(context: Context, groups: List<CommunityGroup>?): String =
            preferences.getString(titleKey, null).orEmpty().ifBlank { describe(context, groups) }

        /** @param groups null while they are not known yet */
        fun describe(context: Context, groups: List<CommunityGroup>?): String = when {
            !kind.needsName || name.isEmpty() -> null
            kind == GROUP -> groups?.find { it.id == name }?.name
            else -> name.substringBefore('@')
        } ?: context.getString(kind.title)

        /** Null until the user has chosen which community, group or person to show. */
        val feed: PostFeed?
            get() = when (kind) {
                SUBSCRIBED -> PostFeed.home(PostFeed.SUBSCRIBED)
                LOCAL -> PostFeed.home(PostFeed.LOCAL)
                ALL -> PostFeed.home(PostFeed.ALL)
                MODERATED -> PostFeed.home(PostFeed.MODERATED)
                COMMUNITY -> name.ifEmpty { null }?.let(PostFeed::community)
                GROUP -> name.ifEmpty { null }?.let(PostFeed::group)
                PERSON -> name.ifEmpty { null }?.let { PostFeed.person(it, PostFeed.SUBMITTED) }
                UPVOTED -> PostFeed.person(accountName!!, PostFeed.UPVOTED)
                DOWNVOTED -> PostFeed.person(accountName!!, PostFeed.DOWNVOTED)
                HIDDEN -> PostFeed.person(accountName!!, PostFeed.HIDDEN)
                SAVED -> PostFeed.person(accountName!!, PostFeed.SAVED)
            }
    }

    /** All tabs of the page. Groups and communities are null while they are not known yet. */
    fun list(context: Context, groups: List<CommunityGroup>?, communities: List<SubscribedSubredditData>?, names: NameSettings): List<HomeTab> {
        val tabs = mutableListOf<HomeTab>()
        chosen.take(count).forEachIndexed { position, tab ->
            tab.feed?.let { tabs += HomeTab(position.toString(), tab.getTitle(context, groups), it) }
        }
        fun addGroups(key: String, groups: List<CommunityGroup>?) {
            if (preferences.getBoolean(key, false)) {
                groups?.mapTo(tabs) { HomeTab(key, it.name, PostFeed.group(it.id)) }
            }
        }
        fun addCommunities(key: String, communities: List<SubscribedSubredditData>?) {
            if (preferences.getBoolean(key, false)) {
                communities?.let(names::list)?.mapTo(tabs) { (name, community) -> HomeTab(key, name, PostFeed.community(community.qualified_name)) }
            }
        }
        addGroups(showFavoriteGroupsKey, groups?.filter { it.isFavorite })
        addGroups(showGroupsKey, groups)
        addCommunities(showFavoriteCommunitiesKey, communities?.filter { it.isFavorite })
        addCommunities(showCommunitiesKey, communities)
        return tabs.ifEmpty { listOf(HomeTab("", context.getString(LOCAL.title), PostFeed.home(PostFeed.LOCAL))) }
    }

    companion object {
        /** How many tabs the user can set up one by one. */
        const val MAX_COUNT = 3

        /** The settings hold positions in this list, so new kinds go to the end. Null was the list of gilded posts. */
        private val STORED_KINDS = listOf(SUBSCRIBED, LOCAL, ALL, COMMUNITY, GROUP, PERSON, UPVOTED, DOWNVOTED, HIDDEN, SAVED, null, MODERATED)
        private val DEFAULTS = listOf(SUBSCRIBED, LOCAL, ALL)
    }
}
