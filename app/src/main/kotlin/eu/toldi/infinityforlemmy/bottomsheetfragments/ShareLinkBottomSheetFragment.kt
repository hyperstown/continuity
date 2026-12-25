package eu.toldi.infinityforlemmy.bottomsheetfragments

import androidx.core.os.bundleOf
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.post.Post

/** Shares or copies the address of a post, or that of what it shows. */
class ShareLinkBottomSheetFragment : OptionsBottomSheetFragment() {
    companion object {
        private const val POST_LINK = "post_link"
        private const val MEDIA_LINK = "media_link"
        private const val POST_TYPE = "post_type"

        /** @param mediaLink the address of what the post shows or links to, or null if there is not just one */
        @JvmStatic
        fun show(activity: BaseActivity, postLink: String, mediaLink: String?, postType: Int) {
            val sheet = ShareLinkBottomSheetFragment()
            sheet.arguments = bundleOf(POST_LINK to postLink, MEDIA_LINK to mediaLink, POST_TYPE to postType)
            sheet.show(activity.supportFragmentManager, null)
        }
    }

    override fun addOptions() {
        val arguments = requireArguments()
        addLink(arguments.getString(POST_LINK)!!, R.drawable.ic_share_24dp, R.string.share_post_link, R.string.copy_post_link)
        val mediaLink = arguments.getString(MEDIA_LINK) ?: return
        when (arguments.getInt(POST_TYPE)) {
            Post.IMAGE_TYPE -> addLink(mediaLink, R.drawable.ic_image_24dp, R.string.share_image_link, R.string.copy_image_link)
            Post.GIF_TYPE -> addLink(mediaLink, R.drawable.ic_image_24dp, R.string.share_gif_link, R.string.copy_gif_link)
            Post.VIDEO_TYPE -> addLink(mediaLink, R.drawable.ic_outline_video_24dp, R.string.share_video_link, R.string.copy_video_link)
            else -> addLink(mediaLink, R.drawable.ic_link, R.string.share_link, R.string.copy_link)
        }
    }

    private fun addLink(link: String, icon: Int, shareText: Int, copyText: Int) {
        val activity = requireActivity() as BaseActivity
        addHeading(link)
        addOption(icon, shareText) { activity.shareText(link) }
        addOption(R.drawable.ic_copy_24dp, copyText) { activity.copyText(link) }
    }
}
