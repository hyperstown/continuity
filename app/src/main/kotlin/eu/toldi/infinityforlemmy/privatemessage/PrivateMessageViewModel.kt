package eu.toldi.infinityforlemmy.privatemessage

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import retrofit2.Call

/** A conversation with [peerId], or the list of all conversations. [unreadOnly] is asked for each page. */
class PrivateMessageViewModel(
    private val api: LemmyPrivateMessageAPI,
    private val account: String,
    private val peerId: Int?,
    private val unreadOnly: () -> Boolean
) : ViewModel() {
    private val loaded = LinkedHashMap<Int, PrivateMessage>()
    private val sentDuringFetch = LinkedHashMap<Int, PrivateMessage>()
    private var page = 1
    private var fetch: Call<String>? = null
    private var exhausted = false
    val rows = MutableLiveData<List<PrivateMessage>>(emptyList())
    val state = MutableLiveData(State.LOADING)

    enum class State { LOADING, MORE, END, ERROR }

    init { loadMore() }

    fun refresh() {
        fetch?.cancel()
        fetch = null
        page = 1
        exhausted = false
        loadMore()
    }

    fun loadMore() {
        if (fetch != null || exhausted) return
        state.value = State.LOADING
        fetch = api.fetch(page, peerId, unreadOnly(), object : LemmyPrivateMessageAPI.Result<List<PrivateMessage>> {
            override fun success(value: List<PrivateMessage>) {
                fetch = null
                if (page == 1) loaded.clear()
                for (message in value) {
                    if (message.belongsTo(account) && (peerId == null || message.peerId(account) == peerId)) {
                        loaded[message.id] = message
                    }
                }
                loaded.putAll(sentDuringFetch)
                sentDuringFetch.clear()
                page++
                exhausted = value.size < LemmyPrivateMessageAPI.PAGE_SIZE
                publish()
                state.value = if (exhausted) State.END else State.MORE
            }

            override fun failure() {
                fetch = null
                state.value = State.ERROR
            }
        })
    }

    private fun publish() {
        val sorted = loaded.values.sortedWith(compareBy<PrivateMessage> { it.published }.thenBy { it.id })
        rows.value = if (peerId != null) sorted else conversationPreviews(sorted.asReversed(), account)
    }

    val readError = MutableLiveData(false)
    private var reading: Call<String>? = null
    private val confirmedRead = mutableSetOf<Int>()

    fun readIncoming() {
        if (peerId == null || reading != null || readError.value == true) return
        val message = loaded.values.firstOrNull {
            !it.sentBy(account) && !it.read && it.id !in confirmedRead
        } ?: return
        reading = api.markRead(message.id, object : LemmyPrivateMessageAPI.Result<Boolean> {
            override fun success(value: Boolean) {
                reading = null
                if (value) {
                    confirmedRead.add(message.id)
                    readIncoming()
                } else failure()
            }

            override fun failure() {
                reading = null
                readError.value = true
            }
        })
    }

    fun retryRead() {
        readError.value = false
        readIncoming()
    }

    fun addSent(message: PrivateMessage) {
        if (message.sentBy(account) && message.peerId(account) == peerId) {
            loaded[message.id] = message
            if (fetch != null) sentDuringFetch[message.id] = message
            publish()
        }
    }

    override fun onCleared() {
        fetch?.cancel()
        reading?.cancel()
    }

    class Factory(private val api: LemmyPrivateMessageAPI, private val account: String, private val peer: Int?,
                  private val unreadOnly: () -> Boolean) : ViewModelProvider.NewInstanceFactory() {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PrivateMessageViewModel(api, account, peer, unreadOnly) as T
    }

    companion object {
        // The latest message is the preview, but older incoming messages can keep the thread unread.
        fun conversationPreviews(newestFirst: List<PrivateMessage>, account: String): List<PrivateMessage> {
            return newestFirst.groupBy { it.peerId(account) }.values.map { thread ->
                thread.first().copy(read = thread.none { !it.sentBy(account) && !it.read })
            }
        }
    }
}
