package eu.toldi.infinityforlemmy.post.row

import android.view.View
import android.view.ViewGroup
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.post.Post

/** Shows the picture, the pictures or the video of a post. */
internal interface PostMedia {
    /** Can be called again for the same post when something about it has changed. */
    fun bind(post: Post)

    /** Lets go of everything that was loaded. */
    fun recycle()

    /** Whether a finger is on something that moves sideways itself. */
    val isTouched: Boolean get() = false
}

/** One picture, or what stands in for it. */
internal class PostPicture(private val rows: PostRows, private val view: ViewGroup, format: PictureFrame.Format) : PostMedia {
    private val frame = PictureFrame(rows, view, format)
    private val isSmall = format == PictureFrame.Format.THUMBNAIL

    override fun bind(post: Post) {
        if (post.postType == Post.TEXT_TYPE) {
            view.visibility = View.GONE
            frame.recycle()
            return
        }
        view.visibility = View.VISIBLE
        val plays = rows.plays(post)
        val isLink = post.postType == Post.LINK_TYPE || post.postType == Post.NO_PREVIEW_LINK_TYPE
        val sign = when {
            post.postType == Post.VIDEO_TYPE || post.postType == Post.GIF_TYPE && (isSmall || !plays) -> R.drawable.ic_play_circle_36dp
            post.postType == Post.GALLERY_TYPE && isSmall -> R.drawable.ic_gallery_24dp
            // The other layouts name the page.
            isLink && rows.isGalleryLayout -> R.drawable.ic_link_post_type_indicator
            else -> 0
        }
        val name = when (post.postType) {
            Post.VIDEO_TYPE -> R.string.post_type_video
            Post.GIF_TYPE -> R.string.post_type_gif
            Post.GALLERY_TYPE -> R.string.post_type_gallery
            else -> if (isLink) R.string.bottom_sheet_post_link else R.string.post_type_image
        }
        frame.show(rows.getPicture(post, isSmall), name, sign, when {
            post.postType == Post.VIDEO_TYPE -> R.drawable.ic_outline_video_24dp
            post.postType == Post.GALLERY_TYPE -> R.drawable.ic_gallery_24dp
            isLink -> R.drawable.ic_link
            else -> R.drawable.ic_image_24dp
        })
    }

    override fun recycle() = frame.recycle()
}
