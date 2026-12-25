package eu.toldi.infinityforlemmy.bottomsheetfragments

import androidx.core.os.bundleOf
import androidx.fragment.app.FragmentActivity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity
import eu.toldi.infinityforlemmy.post.Crosspost
import java.text.NumberFormat

/** Leads to the other posts with the same link. */
class CrosspostsBottomSheetFragment : OptionsBottomSheetFragment() {
    companion object {
        private const val CROSSPOSTS = "crossposts"

        fun show(activity: FragmentActivity, crossposts: List<Crosspost>) {
            CrosspostsBottomSheetFragment().apply { arguments = bundleOf(CROSSPOSTS to ArrayList(crossposts)) }
                .show(activity.supportFragmentManager, null)
        }
    }

    override fun addOptions() {
        addHeading(getString(R.string.crossposted_to))
        @Suppress("DEPRECATION")
        requireArguments().getParcelableArrayList<Crosspost>(CROSSPOSTS)!!.forEach {
            val comments = resources.getQuantityString(R.plurals.n_comments, it.comments, NumberFormat.getInstance().format(it.comments))
            addOption(R.drawable.ic_comment_grey_24dp, "${it.community} · $comments") {
                startActivity(ViewPostDetailActivity.intent(requireActivity(), it.id, 0))
            }
        }
    }
}
