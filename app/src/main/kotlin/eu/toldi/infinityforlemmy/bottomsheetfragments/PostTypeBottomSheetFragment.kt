package eu.toldi.infinityforlemmy.bottomsheetfragments

import androidx.core.os.bundleOf
import androidx.fragment.app.FragmentManager
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.ComposePostActivity
import eu.toldi.infinityforlemmy.composer.PostForm
import eu.toldi.infinityforlemmy.composer.PostType

/** Asks what a new post is about. Where one is being written already, it gets another type. */
class PostTypeBottomSheetFragment : OptionsBottomSheetFragment() {
    override fun addOptions() {
        val composer = activity as? ComposePostActivity
        val community = arguments?.getString(COMMUNITY)
        arguments?.getString(DRAFT)?.let { draft ->
            addOption(R.drawable.ic_edit_24dp, getString(R.string.post_continue_draft, draft)) {
                startActivity(ComposePostActivity.continueDraft(requireContext(), community))
            }
        }
        for (type in PostType.values()) {
            addOption(type.icon, type.title, isCurrent = type == composer?.type) {
                if (composer != null) composer.changeType(type) else startActivity(ComposePostActivity.create(requireContext(), community, type))
            }
        }
    }

    companion object {
        private const val COMMUNITY = "community"
        private const val DRAFT = "draft"

        /**
         * @param community the full name of the community to post in, or null to have it chosen
         * @param draft what was written there and not sent, or null
         */
        @JvmStatic
        fun show(fragments: FragmentManager, community: String?, draft: PostForm?) {
            PostTypeBottomSheetFragment().apply {
                arguments = bundleOf(COMMUNITY to community, DRAFT to draft?.summary)
            }.show(fragments, null)
        }
    }
}
