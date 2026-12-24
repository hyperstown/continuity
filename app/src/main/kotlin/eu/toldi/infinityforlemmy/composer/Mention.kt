package eu.toldi.infinityforlemmy.composer

/** A name that is being typed: of a person after "@", of a community after "!". Lemmy tells the person about it. */
data class Mention(val start: Int, val end: Int, val isCommunity: Boolean, val name: String) {
    /**
     * Writes the whole name with a link to its home, like Lemmy's own website.
     *
     * @param text what the mention was found in
     */
    fun complete(text: CharSequence, fullName: String, address: String): TextEdit {
        val link = "[${if (isCommunity) "!" else "@"}$fullName]($address)"
        return if (end < text.length && text[end].isWhitespace()) TextEdit(start, end, link, start + link.length + 1)
        else TextEdit(start, end, "$link ")
    }

    companion object {
        private val BEGINNING = Regex("(?:^|[\\s(\\[])(@|!|/u/|/c/)([\\p{L}\\p{N}_]*(?:@[\\p{L}\\p{N}_.:-]*)?)$")
        private val REST = Regex("^[\\p{L}\\p{N}_]*(?:@[\\p{L}\\p{N}_.:-]*)?")

        /** The one at the cursor, or null. Its name ends at the cursor, but [end] behind the whole word. */
        fun find(text: CharSequence, cursor: Int): Mention? {
            val line = text.substring(text.lastIndexOf('\n', cursor - 1) + 1, cursor)
            val match = BEGINNING.find(line) ?: return null
            val (sign, name) = match.destructured
            val rest = REST.find(text.substring(cursor))!!.value
            return Mention(cursor - sign.length - name.length, cursor + rest.length, sign == "!" || sign == "/c/", name)
        }
    }
}
