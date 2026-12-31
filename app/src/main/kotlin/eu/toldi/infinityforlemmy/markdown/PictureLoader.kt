package eu.toldi.infinityforlemmy.markdown

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import androidx.appcompat.content.res.AppCompatResources
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.RequestManager
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.bumptech.glide.request.target.Target
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.network.VideoFrame
import eu.toldi.infinityforlemmy.utils.LemmyImage
import io.noties.markwon.image.AsyncDrawable
import io.noties.markwon.image.glide.GlideImagesPlugin.GlideStore
import java.security.MessageDigest

/**
 * Loads the pictures in a text, and the first pictures of its videos.
 *
 * @param maxHeight in pixels, 0 if they may be as high as they need
 */
internal class PictureLoader(private val context: Context, private val glide: RequestManager, private val maxHeight: Int) : GlideStore {
    override fun load(drawable: AsyncDrawable): RequestBuilder<Drawable> {
        val address = drawable.destination
        val request = if (isVideo(address)) {
            glide.load(LemmyImage.still(address, LemmyImage.STILL) ?: VideoFrame(address)).transform(PlaySign(context))
        } else {
            glide.load(address)
        }
        return request.override(context.resources.displayMetrics.widthPixels, if (maxHeight > 0) maxHeight else MAX_TEXTURE)
            .downsample(DownsampleStrategy.CENTER_INSIDE)
    }

    override fun cancel(target: Target<*>) = glide.clear(target)

    /** Tells a video from a picture. */
    private class PlaySign(private val context: Context) : BitmapTransformation() {
        override fun transform(pool: BitmapPool, picture: Bitmap, width: Int, height: Int): Bitmap {
            val result = picture.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(result)
            val size = minOf(result.width, result.height) / 4
            val left = (result.width - size) / 2
            val top = (result.height - size) / 2
            canvas.drawCircle(result.width / 2f, result.height / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SHADE })
            val sign = AppCompatResources.getDrawable(context, R.drawable.ic_play_circle_36dp)!!
            sign.setBounds(left, top, left + size, top + size)
            sign.draw(canvas)
            return result
        }

        override fun updateDiskCacheKey(digest: MessageDigest) = digest.update(NAME.toByteArray())

        override fun equals(other: Any?) = other is PlaySign

        override fun hashCode() = NAME.hashCode()
    }

    private companion object {
        const val NAME = "eu.toldi.infinityforlemmy.markdown.PlaySign"
        const val SHADE = 0x99000000.toInt()
        /** Not every device can draw anything higher. */
        const val MAX_TEXTURE = 4096
    }
}
