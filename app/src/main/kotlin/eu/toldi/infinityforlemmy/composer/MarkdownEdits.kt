package eu.toldi.infinityforlemmy.composer

/** Puts [replacement] in place of everything from [start] to [end], and selects what lies between the last two places. */
data class TextEdit(
    val start: Int,
    val end: Int,
    val replacement: String,
    val selectionStart: Int = start + replacement.length,
    val selectionEnd: Int = selectionStart,
) {
    fun applyTo(text: CharSequence): String = text.replaceRange(start, end, replacement).toString()
}

/** What the formatting bar and the Enter key write into a Markdown text, as Lemmy understands it. */
object MarkdownEdits {
    private val HEADING = Regex("^#{1,6} ")
    private val QUOTE = Regex("^> ?")
    private val BULLET = Regex("^[-*+] ")
    private val NUMBER = Regex("^\\d+[.)] ")

    /** What a line starts with if the next one is to start like it: any quote signs, then a sign of a list. */
    private val CONTINUED = Regex("^((?:> ?)*)(\\s*)(?:([-*+])|(\\d{1,9})([.)]))?( )?")

    /** Puts [marker] on both sides of the selection, or takes it away there. */
    fun surround(text: CharSequence, start: Int, end: Int, marker: String): TextEdit {
        // Markdown ignores a marker next to a space.
        val from = (start until end).firstOrNull { !text[it].isWhitespace() } ?: start
        val to = (from until end).lastOrNull { !text[it].isWhitespace() }?.plus(1) ?: from
        val selected = text.substring(from, to)
        val sign = marker[0]
        val before = (0 until from).reversed().takeWhile { text[it] == sign }.size
        val after = (to until text.length).takeWhile { text[it] == sign }.size
        if (isMarked(before, marker.length) && isMarked(after, marker.length)) {
            return TextEdit(from - marker.length, to + marker.length, selected, from - marker.length, to - marker.length)
        }
        return TextEdit(from, to, marker + selected + marker, from + marker.length, to + marker.length)
    }

    /** Whether some of these signs in a row are the marker: of three stars, one is for italic and two are for bold text. */
    private fun isMarked(signs: Int, length: Int) = signs == length || signs == 3

    /** Makes the selected lines headings of the next lower level, and after the third normal lines again. */
    fun heading(text: CharSequence, start: Int, end: Int): TextEdit {
        val lines = lines(text, start, end)
        val level = HEADING.find(lines.first)?.value?.trim()?.length ?: 0
        val prefix = if (level >= 3) "" else "#".repeat(level + 1) + " "
        return lines.edit { _, line -> prefix + line.replaceFirst(HEADING, "") }
    }

    fun quote(text: CharSequence, start: Int, end: Int): TextEdit {
        val lines = lines(text, start, end)
        val isQuoted = lines.all.all(QUOTE::containsMatchIn)
        return lines.edit(if (isQuoted) null else QUOTE) { _, line -> if (isQuoted) line.replaceFirst(QUOTE, "") else "> $line" }
    }

    /** Puts [quoted] as a quote behind the selection, with room for an answer below it. */
    fun quotation(text: CharSequence, start: Int, end: Int, quoted: String): TextEdit {
        val place = maxOf(start, end)
        val before = when {
            text.substring(0, place).isBlank() || text.startsWith("\n\n", place - 2) -> ""
            text[place - 1] == '\n' -> "\n"
            else -> "\n\n"
        }
        return TextEdit(place, place, before + quoted.trim().lines().joinToString("\n") { "> $it".trimEnd() } + "\n\n")
    }

    fun list(text: CharSequence, start: Int, end: Int, isOrdered: Boolean): TextEdit {
        val lines = lines(text, start, end)
        val sign = if (isOrdered) NUMBER else BULLET
        val isListed = lines.all.all(sign::containsMatchIn)
        return lines.edit(if (isListed) null else sign) { index, line ->
            val item = line.replaceFirst(NUMBER, "").replaceFirst(BULLET, "")
            if (isListed) item else if (isOrdered) "${index + 1}. $item" else "- $item"
        }
    }

    /** Marks a part of a line as code, or whole lines. */
    fun code(text: CharSequence, start: Int, end: Int): TextEdit =
        if (start < end && !text.subSequence(start, end).contains('\n')) surround(text, start, end, "`")
        else block(text, start, end, "```\n", "\n```")

    /** Hides the selection behind the title, or what is typed next. */
    fun spoiler(text: CharSequence, start: Int, end: Int, title: String): TextEdit = block(text, start, end, "::: spoiler $title\n", "\n:::")

    /** Both fences have to stand on lines of their own. */
    private fun block(text: CharSequence, start: Int, end: Int, opening: String, closing: String): TextEdit {
        val before = (if (start > 0 && text[start - 1] != '\n') "\n" else "") + opening
        val after = closing + if (end < text.length && text[end] == '\n') "" else "\n"
        val selected = text.substring(start, end)
        return TextEdit(start, end, before + selected + after, start + before.length, start + before.length + selected.length)
    }

    fun horizontalLine(text: CharSequence, start: Int, end: Int): TextEdit {
        // Right below a text, it would turn that into a heading.
        val before = when {
            start == 0 || text.startsWith("\n\n", start - 2) || start == 1 && text[0] == '\n' -> ""
            text[start - 1] == '\n' -> "\n"
            else -> "\n\n"
        }
        return TextEdit(start, end, "$before---\n")
    }

    fun link(start: Int, end: Int, label: String, address: String): TextEdit =
        TextEdit(start, end, if (label.isBlank()) address.trim() else "[${escape(label.trim())}](${asTarget(address.trim())})")

    /** Puts a picture on a line of its own. */
    fun picture(text: CharSequence, start: Int, end: Int, address: String): TextEdit =
        TextEdit(start, end, (if (start > 0 && text[start - 1] != '\n') "\n" else "") + "![](${asTarget(address)})")

    private fun escape(label: String) = label.replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")

    /** An address with parentheses or spaces needs its own brackets. */
    private fun asTarget(address: String) = if (address.any { it in " ()" }) "<$address>" else address

    /**
     * After the Enter key was pressed right before [cursor]: goes on with the list or quote of the line above, or ends it
     * if nothing was written there. Null for all other lines.
     */
    fun continueLine(text: CharSequence, cursor: Int): TextEdit? {
        val end = cursor - 1
        val start = text.lastIndexOf('\n', end - 1) + 1
        if (end < start) {
            return null
        }
        val line = text.substring(start, end)
        val match = CONTINUED.find(line) ?: return null
        val (quotes, space, bullet, number, dot, gap) = match.destructured
        val isItem = (bullet.isNotEmpty() || number.isNotEmpty()) && gap.isNotEmpty()
        if (quotes.isEmpty() && !isItem) {
            return null
        }
        val prefix = when {
            !isItem -> quotes
            bullet.isNotEmpty() -> "$quotes$space$bullet "
            else -> "$quotes$space${number.toInt() + 1}$dot "
        }
        val isEmpty = line.length == if (isItem) match.value.length else quotes.length
        return if (isEmpty) TextEdit(start, cursor, "") else TextEdit(cursor, cursor, prefix)
    }

    /** The selected lines as a whole. */
    private class Lines(private val text: CharSequence, val start: Int, val end: Int, private val cursor: Int?) {
        val all = text.substring(start, end).split('\n')
        val first get() = all.first()

        /** @param block what the lines start with now, if a line right below that does not would become a part of them */
        fun edit(block: Regex? = null, change: (Int, String) -> String): TextEdit {
            val changed = all.mapIndexed(change).joinToString("\n")
            val next = text.drop(end + 1).lineSequence().first()
            val gap = if (block == null || next.isBlank() || block.containsMatchIn(next)) "" else "\n"
            // The cursor stays at its letter, a selection covers the lines.
            val place = cursor?.let { (it + changed.length - (end - start)).coerceAtLeast(start) }
            return TextEdit(start, end, changed + gap, place ?: start, place ?: (start + changed.length))
        }
    }

    private fun lines(text: CharSequence, start: Int, end: Int): Lines {
        val from = text.lastIndexOf('\n', start - 1) + 1
        // A selection that ends behind a line break does not reach into the next line.
        val last = if (end > start && text[end - 1] == '\n') end - 1 else end
        val to = text.indexOf('\n', last).let { if (it < 0) text.length else it }
        return Lines(text, from, to, start.takeIf { start == end })
    }
}
