package eu.toldi.infinityforlemmy.bottomsheetfragments

import androidx.core.os.bundleOf
import androidx.fragment.app.FragmentActivity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity

/** Leads to the communities that a person moderates. */
class ModeratedCommunitiesBottomSheetFragment : OptionsBottomSheetFragment() {
    companion object {
        private const val NAMES = "names"

        /** @param fullNames for example android@lemmy.world */
        @JvmStatic
        fun show(activity: FragmentActivity, fullNames: List<String>) {
            ModeratedCommunitiesBottomSheetFragment().apply { arguments = bundleOf(NAMES to ArrayList(fullNames)) }
                .show(activity.supportFragmentManager, null)
        }
    }

    override fun addOptions() {
        addHeading(getString(R.string.moderated_communities))
        for (name in requireArguments().getStringArrayList(NAMES)!!) {
            addOption(R.drawable.ic_subreddit_24dp, name) { startActivity(ViewSubredditDetailActivity.intent(requireActivity(), name)) }
        }
    }
}
