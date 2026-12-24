package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import eu.toldi.infinityforlemmy.navigation.FeedAction
import eu.toldi.infinityforlemmy.navigation.FeedActionListener

/** The menu of a screen with posts. */
class FeedActionsBottomSheetFragment : OptionsBottomSheetFragment() {

    companion object {
        private const val ACTIONS = "actions"

        /** @param activity does what the user chooses, so it has to be a [FeedActionListener] */
        @JvmStatic
        fun show(activity: FragmentActivity, actions: List<FeedAction>) {
            FeedActionsBottomSheetFragment().apply {
                arguments = Bundle().apply { putStringArrayList(ACTIONS, actions.mapTo(ArrayList(), FeedAction::name)) }
            }.show(activity.supportFragmentManager, null)
        }
    }

    override fun addOptions() {
        for (action in requireArguments().getStringArrayList(ACTIONS)!!.map(FeedAction::valueOf)) {
            addOption(action.icon, action.title) { (requireActivity() as FeedActionListener).run(action) }
        }
    }
}
