package eu.toldi.infinityforlemmy.inbox

/**
 * Makes one list of several, of which only the beginnings are known at first. All of them begin with the newest thing.
 *
 * @param count how many lists there are
 */
class NewestFirst<T>(count: Int, private val timeOf: (T) -> Long) {
    private class Part<T> {
        val waiting = ArrayDeque<T>()
        var hasMore = true
        val isUnclear get() = waiting.isEmpty() && hasMore
    }

    private val parts = List(count) { Part<T>() }

    /** The numbers of the lists that have to go on before anything else can be taken. */
    val unclear: List<Int> get() = parts.indices.filter { parts[it].isUnclear }

    val isAtEnd: Boolean get() = parts.none { it.hasMore || it.waiting.isNotEmpty() }

    /** @param hasMore whether the list goes on after these */
    fun add(part: Int, things: List<T>, hasMore: Boolean) {
        parts[part].waiting += things
        parts[part].hasMore = hasMore
    }

    /** Hands out everything that nothing can come before any more. */
    fun take(): List<T> {
        val taken = mutableListOf<T>()
        while (parts.none { it.isUnclear }) {
            val next = parts.filter { it.waiting.isNotEmpty() }.maxByOrNull { timeOf(it.waiting.first()) } ?: break
            taken += next.waiting.removeFirst()
        }
        return taken
    }
}
