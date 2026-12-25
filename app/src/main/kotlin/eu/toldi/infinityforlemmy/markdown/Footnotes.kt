package eu.toldi.infinityforlemmy.markdown

import org.commonmark.node.Block
import org.commonmark.node.CustomBlock
import org.commonmark.node.CustomNode
import org.commonmark.node.Document
import org.commonmark.node.Image
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.block.AbstractBlockParser
import org.commonmark.parser.block.AbstractBlockParserFactory
import org.commonmark.parser.block.BlockContinue
import org.commonmark.parser.block.BlockStart
import org.commonmark.parser.block.MatchedBlockParser
import org.commonmark.parser.block.ParserState

/** Where a footnote is mentioned, with its number as the only child. [entry] is what the list of footnotes says about it. */
class FootnoteMention(val entry: Node) : CustomNode()

/**
 * Lemmy's footnotes. `[^1]` belongs to a paragraph that starts with `[^1]:`, and `^[Like this]` says it all in one place. On the website,
 * the texts of the footnotes come at the end of everything, numbered in the order in which they are mentioned.
 */
internal class Footnotes(private val document: Node) {
    private class Footnote(val content: Node) {
        val entry = ListItem()
        var mentions = 0
    }

    private val defined = mutableMapOf<String, Footnote>()
    private val mentioned = mutableListOf<Footnote>()

    /** @param isPartOfAddress tells whether a text has an address where a footnote seems to start */
    fun moveToEnd(isPartOfAddress: (String, Int) -> Boolean) {
        takeDefinitions(document)
        findMentions(document, isPartOfAddress)
        if (mentioned.isEmpty()) {
            return
        }
        val list = OrderedList()
        list.startNumber = 1
        list.delimiter = '.'
        document.appendChild(ThematicBreak())
        document.appendChild(list)
        // Footnotes can mention others, which make this list longer.
        var index = 0
        while (index < mentioned.size) {
            val footnote = mentioned[index++]
            list.appendChild(footnote.entry)
            generateSequence { footnote.content.firstChild }.forEach(footnote.entry::appendChild)
            findMentions(footnote.entry, isPartOfAddress)
        }
    }

    private fun takeDefinitions(parent: Node) {
        var node = parent.firstChild
        while (node != null) {
            val next = node.next
            takeDefinitions(node)
            if (node is Definition) {
                node.unlink()
                defined[node.label] = Footnote(node)
            }
            node = next
        }
    }

    private fun findMentions(parent: Node, isPartOfAddress: (String, Int) -> Boolean) {
        var node = parent.firstChild
        while (node != null) {
            if (node is Text) {
                node = findMention(node, isPartOfAddress)
            } else {
                if (node !is Image) {
                    findMentions(node, isPartOfAddress)
                }
                node = node.next
            }
        }
    }

    /** Puts the first mention in the text behind it. Returns where to look for the next one. */
    private fun findMention(text: Text, isPartOfAddress: (String, Int) -> Boolean): Node? {
        for (found in MENTION.findAll(text.literal)) {
            if (isPartOfAddress(text.literal, found.range.first)) {
                continue
            }
            val label = found.groups[1]?.value
            val rest = Text(text.literal.substring(found.range.last + 1))
            text.insertAfter(rest)
            val footnote = if (label != null) defined[label] else cutOut(rest)
            if (footnote == null) {
                rest.unlink()
                continue
            }
            if (footnote.mentions++ == 0) {
                mentioned += footnote
            }
            val number = mentioned.indexOf(footnote) + 1
            val mention = FootnoteMention(footnote.entry)
            mention.appendChild(Text(if (footnote.mentions == 1) "[$number]" else "[$number:${footnote.mentions - 1}]"))
            text.insertAfter(mention)
            text.literal = text.literal.substring(0, found.range.first)
            val next = mention.next
            if (text.literal.isEmpty()) {
                text.unlink()
            }
            if (rest.literal.isEmpty()) {
                rest.unlink()
                return mention.next
            }
            return next
        }
        return text.next
    }

    /** Takes what a footnote says out of the line, up to the bracket that ends it. That can be several nodes later: it may have links. */
    private fun cutOut(start: Text): Footnote? {
        var depth = 1
        var node: Node? = start
        while (node != null) {
            if (node is Text) {
                for ((index, sign) in node.literal.withIndex()) {
                    depth += when (sign) {
                        '[' -> 1
                        ']' -> -1
                        else -> 0
                    }
                    if (depth == 0) {
                        return Footnote(cutOut(start, node, index))
                    }
                }
            }
            node = node.next
        }
        return null
    }

    private fun cutOut(start: Text, end: Text, index: Int): Node {
        val content = Paragraph()
        val lastWords = Text(end.literal.substring(0, index))
        val rest = end.literal.substring(index + 1)
        if (start !== end) {
            content.appendChild(Text(start.literal))
            generateSequence { start.next.takeIf { it !== end } }.forEach(content::appendChild)
            end.unlink()
        }
        content.appendChild(lastWords)
        start.literal = rest
        return Document().apply { appendChild(content) }
    }

    /** What a footnote says. It ends before the first line that is not indented, unless that one only goes on with a paragraph. */
    private class Definition(val label: String) : CustomBlock()

    private class DefinitionParser(label: String) : AbstractBlockParser() {
        private val definition = Definition(label)

        override fun getBlock(): Block = definition

        override fun isContainer() = true

        override fun canContain(childBlock: Block) = true

        override fun tryContinue(state: ParserState): BlockContinue? = when {
            state.isBlank -> BlockContinue.atIndex(state.nextNonSpaceIndex)
            state.indent >= CODE_INDENT -> BlockContinue.atColumn(state.column + CODE_INDENT)
            else -> BlockContinue.none()
        }
    }

    class DefinitionFactory : AbstractBlockParserFactory() {
        override fun tryStart(state: ParserState, matchedBlockParser: MatchedBlockParser): BlockStart? {
            val start = DEFINITION.matcher(state.line).region(state.nextNonSpaceIndex, state.line.length)
            return if (state.indent < CODE_INDENT && start.lookingAt()) {
                BlockStart.of(DefinitionParser(start.group(1)!!)).atIndex(start.end())
            } else {
                BlockStart.none()
            }
        }
    }

    private companion object {
        const val CODE_INDENT = 4
        val MENTION = Regex("""\[\^([^\s\]]+)]|\^\[""")
        val DEFINITION = Regex("""\[\^([^\s\]]+)]:""").toPattern()
    }
}
