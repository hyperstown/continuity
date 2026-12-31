package eu.toldi.infinityforlemmy.post.row

import android.graphics.drawable.Drawable
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.view.isVisible
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.media.VideoMemory
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.LemmyImage

/**
 * The shape of a video in a list, and the picture that covers it until it plays.
 *
 * Lemmy does not say how large a video is. It begins with the shape of its thumbnail, or as 16:9 without one, and takes its own shape once
 * the player knows it. That is remembered, so that the video has the right size when it comes back into view or its post is opened.
 */
internal class VideoFrame(private val rows: PostRows, view: ViewGroup) {
    private companion object {
        const val DEFAULT_SHAPE = 16 / 9f
        /** A tall video leaves room in the window, so that it can be seen as a whole and scrolled past. */
        const val MAX_SHARE_OF_WINDOW_HEIGHT = 0.8f
    }

    private val frame: AspectRatioFrameLayout = view.findViewById(R.id.post_video_frame)
    private val thumbnail: ImageView = view.findViewById(R.id.post_video_thumbnail)
    private var link = ""

    fun bind(post: Post) {
        link = post.url.orEmpty()
        val preview = post.previews.firstOrNull()
        val shape = VideoMemory.shapes[link]
            ?: preview?.takeIf { it.previewWidth > 0 && it.previewHeight > 0 }?.let { it.previewWidth.toFloat() / it.previewHeight }
        fit(shape ?: DEFAULT_SHAPE)

        thumbnail.isVisible = true
        val picture = preview?.previewUrl ?: post.videoUrl?.let { LemmyImage.still(it, LemmyImage.STILL) }
        if (picture == null) {
            rows.glide.clear(thumbnail)
            return
        }
        rows.glide.load(picture).centerInside().downsample(rows.downsampling).addListener(object : RequestListener<Drawable> {
            override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>?, isFirst: Boolean) = false

            override fun onResourceReady(picture: Drawable, model: Any?, target: Target<Drawable>?, source: DataSource?, isFirst: Boolean): Boolean {
                // The player may have been faster.
                if (shape == null && VideoMemory.shapes[link] == null && picture.intrinsicHeight > 0) {
                    fit(picture.intrinsicWidth.toFloat() / picture.intrinsicHeight)
                }
                return false
            }
        }).into(thumbnail)
    }

    /** @param shape the width of the video divided by its height */
    fun setShape(shape: Float) {
        if (link.isNotEmpty()) {
            VideoMemory.shapes.put(link, shape)
        }
        fit(shape)
    }

    /** To be called once the video itself has something to show. */
    fun uncover() {
        rows.glide.clear(thumbnail)
        thumbnail.isVisible = false
    }

    fun recycle() {
        link = ""
        rows.glide.clear(thumbnail)
    }

    private fun fit(shape: Float) {
        if (rows.fixedHeight != null) {
            frame.setAspectRatio(1f)
            return
        }
        val window = frame.resources.displayMetrics
        val width = if (frame.width > 0) frame.width else window.widthPixels
        frame.setAspectRatio(maxOf(shape, width / (MAX_SHARE_OF_WINDOW_HEIGHT * window.heightPixels)))
    }
}
