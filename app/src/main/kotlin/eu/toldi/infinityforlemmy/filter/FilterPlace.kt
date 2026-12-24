package eu.toldi.infinityforlemmy.filter

import android.content.Context
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.post.PostFeed
import eu.toldi.infinityforlemmy.utils.FilterList

/**
 * Where a filter applies.
 *
 * @param name of the community or person, or the id of the group; null for all of them
 */
data class FilterPlace(val kind: Kind, val name: String? = null) {

    enum class Kind { EVERYWHERE, HOME, COMMUNITY, PERSON, GROUP, SEARCH }

    private fun covers(kind: Kind, name: String?): Boolean = when {
        this.kind == Kind.EVERYWHERE -> true
        this.kind != kind -> false
        this.name == null -> true
        kind == Kind.GROUP -> this.name == name
        // Older versions stored short names, too.
        else -> name != null && FilterList.hasName(this.name, name)
    }

    /**
     * What to call it.
     *
     * @param groups the names of the groups by their ids
     */
    fun describe(context: Context, groups: Map<String, String>): String = when (kind) {
        Kind.EVERYWHERE -> context.getString(R.string.filter_place_everywhere)
        Kind.HOME -> context.getString(R.string.home)
        Kind.SEARCH -> context.getString(R.string.post_filter_usage_search)
        Kind.COMMUNITY -> name?.let { context.getString(R.string.post_filter_usage_community, it) }
            ?: context.getString(R.string.post_filter_usage_embedded_subreddit_all)
        Kind.PERSON -> name?.let { context.getString(R.string.post_filter_usage_user, it) }
            ?: context.getString(R.string.post_filter_usage_embedded_user_all)
        Kind.GROUP -> name?.let { context.getString(R.string.post_filter_usage_multireddit, groups[it] ?: "?") }
            ?: context.getString(R.string.post_filter_usage_embedded_multireddit_all)
    }

    companion object {
        /** The places of a filter that applies to all posts or comments. */
        const val EVERYWHERE = "everywhere"

        /** Reads the places of a filter, each on a line of its own. */
        @JvmStatic
        fun read(places: String): List<FilterPlace> = places.lines().mapNotNull { place ->
            val kind = Kind.entries.find { it.name.equals(place.substringBefore(':').trim(), ignoreCase = true) }
            kind?.let { FilterPlace(it, place.substringAfter(':', "").trim().ifEmpty { null }) }
        }.distinct()

        /** How a filter keeps its places. */
        @JvmStatic
        fun write(places: Collection<FilterPlace>): String = places.joinToString("\n") {
            it.kind.name.lowercase() + if (it.name == null) "" else ":${it.name}"
        }

        /** The place that is this list of posts. */
        @JvmStatic
        fun of(feed: PostFeed): FilterPlace = when (feed.kind) {
            PostFeed.Kind.HOME -> FilterPlace(Kind.HOME)
            PostFeed.Kind.COMMUNITY -> FilterPlace(Kind.COMMUNITY, feed.name)
            PostFeed.Kind.PERSON -> FilterPlace(Kind.PERSON, feed.name)
            PostFeed.Kind.GROUP -> FilterPlace(Kind.GROUP, feed.name)
            PostFeed.Kind.SEARCH -> FilterPlace(Kind.SEARCH)
        }

        /** Whether a filter with these places applies to a list of posts. */
        @JvmStatic
        fun isFor(places: String, feed: PostFeed): Boolean = of(feed).let { of -> read(places).any { it.covers(of.kind, of.name) } }

        /** Whether a filter with these places applies to the comments in a community. */
        @JvmStatic
        fun isForCommunity(places: String, fullName: String): Boolean = read(places).any { it.covers(Kind.COMMUNITY, fullName) }
    }
}
