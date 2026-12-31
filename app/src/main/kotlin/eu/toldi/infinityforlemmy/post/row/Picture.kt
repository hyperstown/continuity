package eu.toldi.infinityforlemmy.post.row

import eu.toldi.infinityforlemmy.media.Media
import eu.toldi.infinityforlemmy.network.VideoFrame
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.LemmyImage
import eu.toldi.infinityforlemmy.utils.MediaKind

/** A picture, and what is known about it before it is loaded. */
internal data class Picture(
    /** What Glide can load it from, the best first. The others are for when that fails. */
    val sources: List<Any>,
    /** The address that the instance gave. If it fails, the user may agree to load it from somewhere else. */
    val original: String,
    /** The height divided by the width, 0 if it is unknown. */
    val shape: Float = 0f,
    val isMoving: Boolean = false,
    val isBlurred: Boolean = false,
    val description: String? = null,
) {
    companion object {
        /** Lemmy makes its previews this large. */
        private const val LARGE_PREVIEW = 512

        /**
         * What a post shows, or null if there is nothing.
         *
         * @param isSmall whether it only appears next to the title
         * @param savesData whether a preview is enough
         * @param plays whether a GIF moves
         */
        fun of(post: Post, isSmall: Boolean, savesData: Boolean, isBlurred: Boolean, plays: Boolean): Picture? {
            val preview = post.previews.firstOrNull()
            val small = preview?.previewUrl.orEmpty()
            val first = post.gallery.firstOrNull()
            val isVideoFirst = first?.kind == MediaKind.VIDEO
            val whole = when (post.postType) {
                Post.IMAGE_TYPE -> post.url
                Post.GIF_TYPE -> post.videoUrl
                Post.GALLERY_TYPE -> first?.address?.takeIf { !isVideoFirst }
                else -> null
            }.orEmpty()
            val isGif = post.postType == Post.GIF_TYPE
            val sources: List<Any> = when {
                small.isEmpty() && whole.isEmpty() ->
                    // Its file may still have to be looked up.
                    (if (isVideoFirst) first?.address else post.videoUrl?.takeIf { post.postType == Post.VIDEO_TYPE })
                        ?.let { ofVideo(it, if (isSmall) LemmyImage.PREVIEW else LemmyImage.STILL, savesData) }.orEmpty()
                isSmall -> listOf(LemmyImage.thumbnail(small.ifEmpty { whole }, LemmyImage.PREVIEW), small, whole)
                isGif && plays -> listOf(whole, small)
                isGif -> listOf(small, whole)
                savesData || isBlurred ->
                    listOf(if (small.isEmpty() || small == whole) LemmyImage.thumbnail(whole, LARGE_PREVIEW) else small,
                        LemmyImage.compressed(whole), whole)
                else -> listOf(LemmyImage.compressed(whole), whole, small)
            }.filter { it != "" }.distinct()
            if (sources.isEmpty()) {
                return null
            }
            val shape = if (preview != null && preview.previewWidth > 0) preview.previewHeight.toFloat() / preview.previewWidth else 0f
            return Picture(sources, whole.ifEmpty { small }, shape, isGif && plays && !isSmall, isBlurred, post.altText)
        }

        /** What a video begins with. Without its server's help, a part of the video has to be loaded for that. */
        private fun ofVideo(address: String, size: Int, savesData: Boolean): List<Any> =
            listOfNotNull(LemmyImage.still(address, size), if (savesData) null else VideoFrame(address))

        /** A page of a gallery, or null for a video that would have to be loaded while the app saves data. */
        fun of(page: Media, savesData: Boolean, isBlurred: Boolean, plays: Boolean): Picture? {
            val address = page.address
            val isGif = page.kind == MediaKind.GIF
            val sources = when {
                page.kind == MediaKind.VIDEO -> ofVideo(address, LemmyImage.STILL, savesData)
                isGif -> listOf(address)
                savesData || isBlurred -> listOf(LemmyImage.thumbnail(address, LARGE_PREVIEW), address)
                else -> listOf(LemmyImage.compressed(address), address)
            }
            return if (sources.isEmpty()) null else Picture(sources.distinct(), address, 0f, isGif && plays, isBlurred, page.caption)
        }
    }
}
