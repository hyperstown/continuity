package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import androidx.fragment.app.Fragment
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils.*

/** Asks how posts should look in a list, and tells the fragment that asked. */
class PostLayoutBottomSheetFragment : OptionsBottomSheetFragment() {

    fun interface Listener {
        /** @param layout one of the POST_LAYOUT constants of SharedPreferencesUtils */
        fun postLayoutSelected(layout: Int)
    }

    companion object {
        private const val CURRENT = "current"

        /** @param fragment gets the answer, so it has to be a [Listener] */
        @JvmStatic
        fun show(fragment: Fragment, current: Int) {
            PostLayoutBottomSheetFragment().apply {
                arguments = Bundle().apply { putInt(CURRENT, current) }
            }.show(fragment.childFragmentManager, null)
        }
    }

    override fun addOptions() {
        val current = requireArguments().getInt(CURRENT)
        for ((layout, title) in listOf(
            POST_LAYOUT_CARD to R.string.post_layout_card,
            POST_LAYOUT_CARD_2 to R.string.post_layout_card_2,
            POST_LAYOUT_CARD_3 to R.string.post_layout_card_3,
            POST_LAYOUT_COMPACT to R.string.post_layout_compact,
            POST_LAYOUT_GALLERY to R.string.post_layout_gallery
        )) {
            addOption(0, title, layout == current) {
                (requireParentFragment() as Listener).postLayoutSelected(layout)
            }
        }
    }
}
