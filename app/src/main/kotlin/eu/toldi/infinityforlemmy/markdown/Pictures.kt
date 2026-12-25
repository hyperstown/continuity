package eu.toldi.infinityforlemmy.markdown

import android.content.Context
import android.graphics.Rect
import android.text.style.URLSpan
import android.view.View
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.MediaActivity
import eu.toldi.infinityforlemmy.media.Media
import eu.toldi.infinityforlemmy.utils.MediaKind
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.MarkwonVisitor
import io.noties.markwon.core.CoreProps
import io.noties.markwon.image.AsyncDrawable
import io.noties.markwon.image.AsyncDrawableSpan
import io.noties.markwon.image.ImageSize
import io.noties.markwon.image.ImageSizeResolver
import org.commonmark.node.Image
import org.commonmark.node.Link
import kotlin.math.roundToInt

// Lemmy also plays videos and sounds that are written like pictures: ![A train](https://example.org/train.mp4)

internal fun isVideo(address: String) = MediaKind.of(null, address) == MediaKind.VIDEO

private fun signOf(address: String) = if (isVideo(address)) "🎞️ " else if (MediaKind.isSound(address)) "🔊 " else "🖼️ "

private fun nameOf(context: Context, address: String) = context.getString(
    if (isVideo(address)) R.string.post_type_video else if (MediaKind.isSound(address)) R.string.sound else R.string.post_type_image)

private fun writeLink(context: Context, visitor: MarkwonVisitor, image: Image) {
    val address = image.destination
    val start = visitor.length()
    visitor.builder().append(signOf(address))
    val signEnd = visitor.length()
    visitor.visitChildren(image)
    if (visitor.length() == signEnd) {
        visitor.builder().append(nameOf(context, address))
    }
    CoreProps.LINK_DESTINATION.set(visitor.renderProps(), address)
    visitor.setSpansForNodeOptional(Link::class.java, start)
}

/**
 * Shows the pictures in a text, and videos with their first picture. A tap opens them on the whole screen. Sounds become links.
 *
 * @param maxHeight in pixels, 0 if they may be as high as they need
 */
internal class PicturesPlugin(private val context: Context, private val maxHeight: Int) : AbstractMarkwonPlugin() {
    override fun configureVisitor(builder: MarkwonVisitor.Builder) {
        builder.on(Image::class.java) { visitor, image ->
            val address = image.destination
            if (MediaKind.isSound(address)) {
                writeLink(context, visitor, image)
                return@on
            }
            val start = visitor.length()
            // Can be read until the picture is there, and if there is none.
            visitor.visitChildren(image)
            val description = visitor.builder().substring(start)
            if (description.isEmpty()) {
                visitor.builder().append(signOf(address) + nameOf(context, address))
            }
            val configuration = visitor.configuration()
            val isEmoji = LemmyMarkdown.isEmoji(image)
            val picture = AsyncDrawable(address, configuration.asyncDrawableLoader(), configuration.imageSizeResolver(), EMOJI.takeIf { isEmoji })
            visitor.setSpans(start, AsyncDrawableSpan(configuration.theme(), picture,
                if (isEmoji) AsyncDrawableSpan.ALIGN_CENTER else AsyncDrawableSpan.ALIGN_BOTTOM, !isEmoji))
            if (!isEmoji) {
                visitor.setSpans(start, Opener(address, description))
            }
        }
    }

    override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
        builder.imageSizeResolver(object : ImageSizeResolver() {
            override fun resolveImageSize(drawable: AsyncDrawable): Rect {
                val width = drawable.result.intrinsicWidth.coerceAtLeast(1)
                val height = drawable.result.intrinsicHeight.coerceAtLeast(1)
                // The pixels of websites are about as large on every screen.
                var scale = minOf(context.resources.displayMetrics.density, drawable.lastKnownCanvasWidth / width.toFloat())
                if (maxHeight > 0) {
                    scale = minOf(scale, maxHeight / height.toFloat())
                }
                drawable.imageSize?.let { scale = minOf(scale, it.width.value * drawable.lastKnowTextSize / width) }
                return Rect(0, 0, (width * scale).roundToInt(), (height * scale).roundToInt())
            }
        })
    }

    private class Opener(address: String, private val description: String) : URLSpan(address) {
        override fun onClick(view: View) {
            view.context.startActivity(MediaActivity.intent(view.context, Media.inText(url, description), ""))
        }
    }

    private companion object {
        /** On Lemmy's website, an emoji of the instance is at most four times as wide as a letter is high. */
        val EMOJI = ImageSize(ImageSize.Dimension(4f, "em"), null)
    }
}

/**
 * Shows links with the descriptions of the pictures and videos in a text instead, so that they are only loaded when the user
 * wants to see them.
 */
internal class PictureLinksPlugin(private val context: Context) : AbstractMarkwonPlugin() {
    override fun configureVisitor(builder: MarkwonVisitor.Builder) {
        builder.on(Image::class.java) { visitor, image ->
            if (LemmyMarkdown.isEmoji(image)) {
                visitor.visitChildren(image)
            } else {
                writeLink(context, visitor, image)
            }
        }
    }
}
