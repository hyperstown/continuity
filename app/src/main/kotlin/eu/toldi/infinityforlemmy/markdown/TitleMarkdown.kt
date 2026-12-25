package eu.toldi.infinityforlemmy.markdown

import android.content.Context
import io.noties.markwon.Markwon
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.inlineparser.BackticksInlineProcessor
import io.noties.markwon.inlineparser.MarkwonInlineParser
import org.commonmark.ext.gfm.strikethrough.internal.StrikethroughDelimiterProcessor
import org.commonmark.internal.inline.AsteriskDelimiterProcessor
import org.commonmark.internal.inline.UnderscoreDelimiterProcessor
import org.commonmark.node.LinkReferenceDefinition
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.parser.InlineParserContext
import org.commonmark.parser.delimiter.DelimiterProcessor

/**
 * The title of a post can stress words, strike them or show them as code. The rest of Markdown shows as it was typed, as on Lemmy's
 * website: links, headings, lists and even a backslash.
 */
object TitleMarkdown {
    private const val SIGNS = "*_`~"
    private var markwon: Markwon? = null

    /** To be called on the main thread. */
    @JvmStatic
    fun read(title: String, context: Context): CharSequence {
        if (title.none { it in SIGNS }) {
            return title
        }
        val markwon = markwon
            ?: Markwon.builder(context.applicationContext).usePlugin(StrikethroughPlugin.create()).build().also { markwon = it }
        return markwon.render(parse(title))
    }

    @JvmStatic
    fun parse(title: String): Node {
        // A whole parser would look for blocks first, and take "[Solved]: thanks!" for the address of a link.
        val parser = MarkwonInlineParser(NoLinks, false, listOf(BackticksInlineProcessor()),
            listOf(AsteriskDelimiterProcessor(), UnderscoreDelimiterProcessor(), StrikethroughDelimiterProcessor()))
        return Paragraph().also { parser.parse(title, it) }
    }

    private object NoLinks : InlineParserContext {
        override fun getCustomDelimiterProcessors(): List<DelimiterProcessor> = emptyList()

        override fun getLinkReferenceDefinition(label: String?): LinkReferenceDefinition? = null
    }
}
