package eu.toldi.infinityforlemmy.bottomsheetfragments

import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.EditFilterActivity
import eu.toldi.infinityforlemmy.filter.FilterPlace
import eu.toldi.infinityforlemmy.filter.FilterPlace.Kind

/** The places where a filter can apply, to choose another one. */
class FilterPlaceBottomSheetFragment : OptionsBottomSheetFragment() {
    override fun addOptions() {
        val screen = activity as EditFilterActivity
        addOption(R.drawable.ic_filter_24dp, R.string.filter_place_everywhere) { screen.pick(Kind.EVERYWHERE) }
        if (screen.isForComments) {
            addOption(R.drawable.ic_subreddit_24dp, R.string.community) { screen.pick(Kind.COMMUNITY) }
            return
        }
        addOption(R.drawable.ic_home_black_24dp, R.string.home) { screen.pick(Kind.HOME) }
        addOption(R.drawable.ic_search_24dp, R.string.post_filter_usage_search) { screen.pick(Kind.SEARCH) }
        addKind(screen, Kind.COMMUNITY, R.drawable.ic_subreddit_24dp, R.string.community, R.string.post_filter_usage_embedded_subreddit_all)
        addKind(screen, Kind.PERSON, R.drawable.ic_user_24dp, R.string.user, R.string.post_filter_usage_embedded_user_all)
        addKind(screen, Kind.GROUP, R.drawable.ic_multi_reddit_24dp, R.string.multi_reddit, R.string.post_filter_usage_embedded_multireddit_all)
    }

    private fun addKind(screen: EditFilterActivity, kind: Kind, icon: Int, one: Int, all: Int) {
        addOption(icon, one) { screen.pick(kind) }
        addOption(icon, all) { screen.add(listOf(FilterPlace(kind))) }
    }
}
