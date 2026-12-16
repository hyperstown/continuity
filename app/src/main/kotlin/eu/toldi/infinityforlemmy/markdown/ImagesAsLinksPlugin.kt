package eu.toldi.infinityforlemmy.markdown

import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonVisitor
import io.noties.markwon.core.CoreProps
import org.commonmark.node.Image
import org.commonmark.node.Link

/**
 * Renders Markdown images as links labelled with their alt text, so readers load an image only when they
 * tap it. Used for comments when images-as-links is on, and in data-saving mode.
 */
class ImagesAsLinksPlugin(private val fallbackLabel: String) : AbstractMarkwonPlugin() {
    override fun configureVisitor(builder: MarkwonVisitor.Builder) {
        builder.on(Image::class.java) { visitor, image ->
            val start = visitor.length()
            visitor.builder().append("🖼️ ")
            val labelStart = visitor.length()
            visitor.visitChildren(image)
            if (visitor.length() == labelStart) visitor.builder().append(fallbackLabel)
            CoreProps.LINK_DESTINATION.set(visitor.renderProps(), image.destination)
            visitor.setSpansForNodeOptional(Link::class.java, start)
        }
    }
}
