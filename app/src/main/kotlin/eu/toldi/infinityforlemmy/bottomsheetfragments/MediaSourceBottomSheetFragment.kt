package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import androidx.fragment.app.FragmentManager
import eu.toldi.infinityforlemmy.R

/** Asks where a picture or video comes from. The activity has to be a [Listener]. */
class MediaSourceBottomSheetFragment : OptionsBottomSheetFragment() {
    interface Listener {
        fun onFileWanted()

        fun onCameraWanted(isVideo: Boolean)

        fun onKnownPictureChosen(address: String)
    }

    override fun addOptions() {
        val listener = activity as Listener
        val isForVideos = requireArguments().getBoolean(VIDEOS)
        addOption(R.drawable.ic_outline_select_photo_24dp, if (isForVideos) R.string.media_choose_file else R.string.media_choose_picture) { listener.onFileWanted() }
        addOption(R.drawable.ic_outline_add_a_photo_24dp, R.string.media_take_picture) { listener.onCameraWanted(false) }
        if (isForVideos) {
            addOption(R.drawable.ic_outline_video_24dp, R.string.media_record_video) { listener.onCameraWanted(true) }
        }
        for ((index, address) in requireArguments().getStringArrayList(KNOWN)!!.withIndex()) {
            addOption(R.drawable.ic_image_24dp, getString(R.string.media_uploaded_picture, index + 1)) { listener.onKnownPictureChosen(address) }
        }
    }

    companion object {
        private const val VIDEOS = "videos"
        private const val KNOWN = "known"

        /** @param known the addresses of pictures that were uploaded before and can be used again */
        fun show(fragments: FragmentManager, isForVideos: Boolean, known: List<String>) {
            MediaSourceBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(VIDEOS, isForVideos)
                    putStringArrayList(KNOWN, ArrayList(known))
                }
            }.show(fragments, null)
        }
    }
}
