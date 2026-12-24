package eu.toldi.infinityforlemmy.inbox

import android.app.Application
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.composer.Drafts
import eu.toldi.infinityforlemmy.dto.PrivateMessageDTO
import eu.toldi.infinityforlemmy.events.PrivateMessageChangedEvent
import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import retrofit2.Call
import javax.inject.Inject
import javax.inject.Named

/** The conversation of the current account with one person. */
class ConversationModel(application: Application) : AndroidViewModel(application) {
    /** What the screen shows, from the bottom to the top. */
    sealed class Line {
        /** @property hasInfo whether to say when it was written, because the next one does not follow at once */
        data class Message(val message: PrivateMessage, val hasInfo: Boolean) : Line()

        /** There are older messages, or nobody knows yet. @property isLoading whether they are on their way */
        data class Older(val isLoading: Boolean) : Line()

        /** They did not arrive. */
        data class Failed(val failure: LoadFailure) : Line()

        /** The two have not written to each other yet. */
        object None : Line()
    }

    /** Something that the user has sent. */
    sealed class Sending {
        object Now : Sending()

        class Done(val text: String) : Sending()

        class Failed(val failure: LoadFailure) : Sending()
    }

    companion object {
        /** A message that comes later than this after the one before it does not belong to it. */
        private const val PAUSE = 5 * 60 * 1000L

        fun arrange(newestFirst: List<PrivateMessage>): List<Line.Message> = newestFirst.mapIndexed { index, message ->
            val next = newestFirst.getOrNull(index - 1)
            Line.Message(message, next == null || next.author.id != message.author.id || next.published - message.published > PAUSE)
        }
    }

    @Inject @field:Named("no_oauth") lateinit var retrofit: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences

    /** The full name of the user's account. */
    val account: String?
    private val accessToken: String?
    private val marker = ReadMarker(application)
    private val history = MessageHistory()
    /** What the screen was opened for: a full name. */
    private lateinit var name: String
    /** The other person, as soon as it is known who that is. */
    var peer: BasicUserInfo? = null
        private set
    /** Where [Drafts] keep what the user has not sent yet. The composer looks there, too. */
    lateinit var draftKey: String
        private set
    private var hasFirstPage = false
    /** The request for messages that is on its way; there is one at a time. */
    private var loading: Call<String>? = null
    private var failure: LoadFailure? = null
    private val sentMeanwhile = mutableSetOf<Int>()
    private val shownLines = MutableLiveData<List<Line>>(listOf(Line.Older(true)))
    private val shownSending = MutableLiveData<Sending?>()

    val lines: LiveData<List<Line>> get() = shownLines
    /** What became of the message that was sent last, until [forgetSending]. */
    val sending: LiveData<Sending?> get() = shownSending

    init {
        (application as Infinity).appComponent.inject(this)
        account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        accessToken = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        EventBus.getDefault().register(this)
    }

    /** Has to be called first. Later calls do nothing. */
    fun open(name: String, peer: BasicUserInfo?) {
        if (!::name.isInitialized) {
            this.name = name
            this.peer = peer
            draftKey = Drafts.key(account, retrofit.baseURL, Drafts.MESSAGE, name)
        }
    }

    private val api get() = retrofit.retrofit.create(LemmyAPI::class.java)

    fun find(id: Int): PrivateMessage? = history[id]

    // Loading

    /** Looks whether there is something new. */
    fun check() = when {
        loading != null -> Unit
        !hasFirstPage -> loadNewest()
        // One message is enough to see that, and much less to load.
        else -> loadPage(1, 1) { page -> if (page.firstOrNull() != history.all.firstOrNull { !it.isDeleted }) loadNewest() }
    }

    /** Loads what is missing at the top. */
    fun loadOlder() = when {
        loading != null || hasFirstPage && history.isComplete -> Unit
        !hasFirstPage -> loadNewest()
        else -> loadPage(history.nextPage, MessageHistory.PAGE_SIZE, history::addOlder)
    }

    private fun loadNewest() {
        if (peer != null) {
            sentMeanwhile.clear()
            loadPage(1, MessageHistory.PAGE_SIZE) { page ->
                hasFirstPage = true
                history.renew(page, sentMeanwhile)
            }
        } else {
            load(askForPeer(), BasicUserInfo::readAnswer) {
                peer = it
                loadNewest()
            }
        }
    }

    private fun askForPeer() = api.userInfo(name, accessToken)

    private fun loadPage(page: Int, size: Int, onLoaded: (List<PrivateMessage>) -> Unit) =
        load(api.privateMessageList(page, size, false, accessToken, peer!!.id), PrivateMessage::readList) {
            onLoaded(it)
            // Also those where that did not work before.
            for (message in history.all.filter { message -> message.isUnreadBy(account) }) {
                marker.mark(InboxKind.MESSAGE, message.id, isRead = true, isQuiet = true)
            }
        }

    private fun <T> load(call: Call<String>, reader: ApiCall.Reader<T>, onLoaded: (T) -> Unit) {
        loading = call
        failure = null
        ApiCall.start(call, reader, object : ApiCall.Listener<T> {
            override fun onSuccess(result: T) {
                loading = null
                onLoaded(result)
                show()
            }

            override fun onFailure(reason: LoadFailure) {
                loading = null
                failure = reason
                show()
            }
        })
        show()
    }

    private fun show() {
        val messages = arrange(history.all)
        val failure = failure
        val top = when {
            messages.isNotEmpty() && history.isComplete -> null
            // Only where something is missing: what is new is looked for again soon.
            failure != null && !history.isComplete -> Line.Failed(failure)
            !history.isComplete -> Line.Older(loading != null)
            else -> Line.None
        }
        shownLines.value = messages + listOfNotNull(top)
    }

    // Changes

    fun send(text: String) {
        val peer = peer
        shownSending.value = Sending.Now
        if (peer == null) {
            // The screen has just been opened, or could not load anything so far.
            deliver(askForPeer(), BasicUserInfo::readAnswer) {
                this.peer = it
                send(text)
            }
            return
        }
        deliver(api.privateMessageSend(PrivateMessageDTO(peer.id, text, accessToken)), PrivateMessage::readAnswer) { message ->
            Drafts.delete(getApplication(), draftKey)
            sentMeanwhile += message.id
            history.put(message)
            show()
            shownSending.value = Sending.Done(text)
        }
    }

    private fun <T> deliver(call: Call<String>, reader: ApiCall.Reader<T>, onDelivered: (T) -> Unit) =
        ApiCall.start(call, reader, object : ApiCall.Listener<T> {
            override fun onSuccess(result: T) = onDelivered(result)

            override fun onFailure(failure: LoadFailure) {
                shownSending.value = Sending.Failed(failure)
            }
        })

    fun forgetSending() {
        shownSending.value = null
    }

    @Subscribe
    fun onMessageChanged(event: PrivateMessageChangedEvent) {
        val message = event.message
        val isKnown = history[message.id] != null
        // The composer has just sent it, with this account or another one.
        val isNew = !isKnown && hasFirstPage && message.isBy(account) && message.recipient.id == peer?.id
        if (isNew) {
            sentMeanwhile += message.id
        }
        if (isKnown || isNew) {
            history.put(message)
            show()
        }
    }

    @Subscribe
    fun onReadStateChanged(state: ReadState) {
        val message = if (state.kind == InboxKind.MESSAGE) history[state.id] else null
        if (message != null) {
            history.put(message.copy(isRead = state.isRead))
            show()
        }
    }

    override fun onCleared() {
        EventBus.getDefault().unregister(this)
        loading?.cancel()
    }
}
