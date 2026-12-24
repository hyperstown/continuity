package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.FetchRandomSubredditOrPostActivity

/** Asks what to open at random, and opens it. */
class RandomBottomSheetFragment : OptionsBottomSheetFragment() {

    companion object {
        private const val NSFW = "nsfw"

        /** @param nsfw whether to offer NSFW communities and posts, too */
        @JvmStatic
        fun show(activity: FragmentActivity, nsfw: Boolean) {
            RandomBottomSheetFragment().apply {
                arguments = Bundle().apply { putBoolean(NSFW, nsfw) }
            }.show(activity.supportFragmentManager, null)
        }
    }

    override fun addOptions() {
        addRandomOption(R.string.random_community, isPost = false, isNsfw = false)
        addRandomOption(R.string.random_post, isPost = true, isNsfw = false)
        if (requireArguments().getBoolean(NSFW)) {
            addRandomOption(R.string.random_nsfw_community, isPost = false, isNsfw = true)
            addRandomOption(R.string.random_nsfw_post, isPost = true, isNsfw = true)
        }
    }

    private fun addRandomOption(title: Int, isPost: Boolean, isNsfw: Boolean) = addOption(0, title) {
        startActivity(FetchRandomSubredditOrPostActivity.intent(requireContext(), isPost, isNsfw))
    }
}
