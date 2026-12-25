package eu.toldi.infinityforlemmy.utils

/**
 * The name of a community or a person the way people type it: tea or tea@example.org for either of them, !tea@example.org or
 * c/tea for a community, @tea@example.org or u/tea for a person.
 *
 * @param fullName without the sign; it has a host only if one was typed
 * @param isAddress whether this leads to just one community or person, so that nobody can mean anything else
 */
data class TypedName(val fullName: String, val canBeCommunity: Boolean, val canBePerson: Boolean, val isAddress: Boolean) {
    /** What an instance searches for: names do not contain their host there. */
    val name get() = fullName.substringBefore('@')
    val hasHost get() = '@' in fullName

    companion object {
        private val PATTERN = Regex("""(!|@|/?[cu]/)?([\p{L}\p{N}_.-]+(?:@[\p{L}\p{N}.-]+(?::\d+)?)?)""")

        /** Null if the text cannot be a name. */
        @JvmStatic
        fun read(text: String): TypedName? {
            val (sign, fullName) = PATTERN.matchEntire(text.trim())?.destructured ?: return null
            val isPath = sign.endsWith("/")
            return TypedName(fullName, sign != "@" && !sign.endsWith("u/"), sign != "!" && !sign.endsWith("c/"),
                isPath || sign.isNotEmpty() && '@' in fullName)
        }
    }
}
