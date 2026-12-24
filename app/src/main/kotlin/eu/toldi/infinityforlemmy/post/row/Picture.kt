package eu.toldi.infinityforlemmy.post.row

import eu.toldi.infinityforlemmy.network.VideoFrame
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.LemmyImage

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
            val whole = when (post.postType) {
                Post.IMAGE_TYPE -> post.url
                Post.GIF_TYPE -> post.videoUrl
                Post.GALLERY_TYPE -> post.gallery.firstOrNull()?.url
                else -> null
            }.orEmpty()
            val isGif = post.postType == Post.GIF_TYPE
            val sources: List<Any> = when {
                small.isEmpty() && whole.isEmpty() ->
                    // Its file may still have to be looked up, and a small part of it has to be loaded.
                    if (post.postType == Post.VIDEO_TYPE && !savesData && !(post.isRedgifs || post.isStreamable)) {
                        listOf(VideoFrame(post.videoUrl))
                    } else {
                        emptyList()
                    }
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

        /** A page of a gallery. */
        fun of(page: Post.Gallery, savesData: Boolean, isBlurred: Boolean, plays: Boolean): Picture {
            val address = page.url
            val sources = when {
                page.mediaType == Post.Gallery.TYPE_GIF -> listOf(address)
                savesData || isBlurred -> listOf(LemmyImage.thumbnail(address, LARGE_PREVIEW), address)
                else -> listOf(LemmyImage.compressed(address), address)
            }
            return Picture(sources.distinct(), address, 0f, page.mediaType == Post.Gallery.TYPE_GIF && plays, isBlurred, page.caption)
        }
    }
}
