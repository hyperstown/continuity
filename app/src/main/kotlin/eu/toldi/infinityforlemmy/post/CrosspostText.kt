package eu.toldi.infinityforlemmy.post

/**
 * Lemmy does not say which post another one was made from, but its website and most apps write it above the text, which they quote:
 * "cross-posted from: https://example.org/post/1". The website does that in the language of the user.
 */
object CrosspostText {
    /** A line that ends in the address of a post, without another address before it. */
    private val FIRST_LINE = Regex("""^((?!https?://)[^\n]){0,60}?\b(https?://[^\s/]+/post/\d+)/?\s*$""")

    /** The address of the post that a text comes from, or null. */
    @JvmStatic
    fun findOriginal(text: String?): String? {
        val lines = text.orEmpty().trim().lines()
        val address = FIRST_LINE.find(lines.first())?.groupValues?.get(2)
        val isQuote = lines.size > 1 && lines.drop(1).all { it.isBlank() || it.startsWith(">") }
        return address?.takeIf { isQuote || lines.first().startsWith("cross", ignoreCase = true) }
    }
}
