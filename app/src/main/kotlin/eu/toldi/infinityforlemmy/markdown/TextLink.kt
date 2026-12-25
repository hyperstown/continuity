package eu.toldi.infinityforlemmy.markdown

import android.text.Spanned
import android.view.View
import io.noties.markwon.core.spans.LinkSpan

/** A link that can be seen in a text, so not one that a closed spoiler hides. */
class TextLink private constructor(private val span: LinkSpan, val label: String) {
    /** As the text gives it: without an instance if it is one such as /c/tea@example.org */
    val address: String get() = span.link

    /**
     * Does the same as a tap on the link in the text.
     *
     * @param view shows the text
     */
    fun open(view: View) = span.onClick(view)

    companion object {
        /** The links in their order, and only one for each address. */
        fun find(text: Spanned): List<TextLink> = text.getSpans(0, text.length, LinkSpan::class.java)
            // An address that is written out as the label of another link looks like two.
            .filter { link -> text.getSpanStart(link).let { text.getSpans(it, it + 1, LinkSpan::class.java).first() === link } }
            .sortedBy(text::getSpanStart)
            .distinctBy { it.link }
            .map { TextLink(it, text.substring(text.getSpanStart(it), text.getSpanEnd(it)).trim()) }
    }
}
