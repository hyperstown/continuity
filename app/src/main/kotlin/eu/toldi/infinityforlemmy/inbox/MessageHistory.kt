package eu.toldi.infinityforlemmy.inbox

/** The messages of a conversation that are here so far: the newest ones, without a gap. */
class MessageHistory {
    companion object {
        /** How many messages a page has, unless it is the last one. */
        const val PAGE_SIZE = 25
    }

    private val messages = HashMap<Int, PrivateMessage>()
    /** How many pages brought nothing new. */
    private var skipped = 0

    /** Whether there is nothing before the oldest message. */
    var isComplete = false
        private set

    /** All of them, the newest one first. */
    val all: List<PrivateMessage>
        get() = messages.values.sortedWith(compareByDescending<PrivateMessage> { it.published }.thenByDescending { it.id })

    /** The number of the page with older messages. The instance does not count deleted ones. */
    val nextPage: Int get() = messages.values.count { !it.isDeleted } / PAGE_SIZE + 1 + skipped

    operator fun get(id: Int): PrivateMessage? = messages[id]

    /** Adds a message, or shows what became of it. */
    fun put(message: PrivateMessage) {
        messages[message.id] = message
    }

    fun addOlder(page: List<PrivateMessage>) {
        val hasNew = page.any { it.id !in messages }
        page.forEach(::put)
        if (page.size < PAGE_SIZE) {
            isComplete = true
        } else if (!hasNew) {
            skipped++
        }
    }

    /**
     * Takes over the first page. What is missing there although it is not older was deleted. If so much has come since the
     * last time that something may be missing in between, everything before is forgotten.
     *
     * @param sent the ids of messages that were sent while the page was on its way
     */
    fun renew(page: List<PrivateMessage>, sent: Set<Int> = emptySet()) {
        val isLast = page.size < PAGE_SIZE
        val isConnected = isLast || page.any { it.id in messages }
        val ids = page.map { it.id }.toSet()
        messages.values.removeAll { message ->
            message.id !in ids && message.id !in sent && (!isConnected
                    // Deleted messages stay for as long as the screen, so that the user can bring them back.
                    || !message.isDeleted && (isLast || message.published > page.last().published))
        }
        page.forEach(::put)
        if (isLast) {
            isComplete = true
        } else if (!isConnected) {
            isComplete = false
            skipped = 0
        }
    }
}
