package eu.toldi.infinityforlemmy.fragments

import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import eu.toldi.infinityforlemmy.media.MediaModel
import eu.toldi.infinityforlemmy.utils.MediaKind

/** One page of the viewer. */
abstract class MediaPageFragment : Fragment() {
    companion object {
        private const val INDEX = "index"

        /** @param index which of the viewer's media to show, counted from 0 */
        fun create(index: Int, kind: MediaKind): MediaPageFragment {
            val page = if (kind == MediaKind.VIDEO) VideoFragment() else PictureFragment()
            page.arguments = bundleOf(INDEX to index)
            return page
        }
    }

    /** Whether the user has enlarged what is on the page. They need their finger to move it around then. */
    abstract val isZoomed: Boolean

    protected val index get() = requireArguments().getInt(INDEX)
    protected val model get() = MediaModel.of(requireActivity())

    protected fun toggleBars() {
        model.areBarsShown.value = model.areBarsShown.value != true
    }
}
