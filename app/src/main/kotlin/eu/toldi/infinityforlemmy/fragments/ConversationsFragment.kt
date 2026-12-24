package eu.toldi.infinityforlemmy.fragments

import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.AppComponent
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.SortType
import eu.toldi.infinityforlemmy.activities.ConversationActivity
import eu.toldi.infinityforlemmy.adapters.ListingAdapter
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.ListingViewModel
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.bottomsheetfragments.MessageMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.events.BlockChangedEvent
import eu.toldi.infinityforlemmy.events.PrivateMessageChangedEvent
import eu.toldi.infinityforlemmy.inbox.Conversation
import eu.toldi.infinityforlemmy.inbox.ConversationListAdapter
import eu.toldi.infinityforlemmy.inbox.ConversationLoader
import eu.toldi.infinityforlemmy.inbox.InboxKind
import eu.toldi.infinityforlemmy.inbox.MessageActions
import eu.toldi.infinityforlemmy.inbox.MessageRows
import eu.toldi.infinityforlemmy.inbox.PrivateMessage
import eu.toldi.infinityforlemmy.inbox.ReadState
import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.utils.Repeat
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import javax.inject.Inject
import javax.inject.Named

/** The people whom the current account has written with. */
class ConversationsFragment : ListingFragment<Conversation>(), MessageRows.Listener, MessageMenuBottomSheetFragment.Host {
    private companion object {
        /** How often to look for new messages. */
        const val PERIOD_MILLIS = 15_000L
    }

    @Inject @field:Named("default") lateinit var settings: SharedPreferences

    override lateinit var messageActions: MessageActions
        private set

    private lateinit var adapter: ConversationListAdapter

    override fun inject(component: AppComponent) = component.inject(this)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        messageActions = MessageActions(activity)
        val view = super.onCreateView(inflater, container, savedInstanceState)
        EventBus.getDefault().register(this)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) =
        viewLifecycleOwner.lifecycle.addObserver(Repeat(PERIOD_MILLIS, ::check))

    override fun onStart() {
        super.onStart()
        if (readSettings() != adapter.rows.settings) {
            rebuildRows()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        EventBus.getDefault().unregister(this)
    }

    private fun readSettings() = CommentSettings.read(activity, settings, currentAccount)

    private val isUnreadOnly get() = settings.getBoolean(SharedPreferencesUtils.INBOX_UNREAD_ONLY, false)

    override fun createModel(sortType: SortType): ListingViewModel<Conversation> {
        val api = retrofit.retrofit.create(LemmyAPI::class.java)
        val account = accountName
        val token = accessToken
        val settings = settings
        return ListingViewModel.of(this, {
            ConversationLoader(api, account, token, settings.getBoolean(SharedPreferencesUtils.INBOX_UNREAD_ONLY, false))
        }, sortType)
    }

    override fun createAdapter(retryLoadingMore: Runnable): ListingAdapter<Conversation, *> {
        adapter = ConversationListAdapter(MessageRows(activity, Glide.with(this), readSettings(), accountName, this), retryLoadingMore)
        return adapter
    }

    override fun hasLines() = true

    override fun getEmptyText() = if (isUnreadOnly) R.string.inbox_nothing_unread else R.string.no_conversations

    override fun getFailureText() = R.string.load_messages_failed

    // New messages

    /** Loads the list again if there is a newer message than it knows, unless the user is somewhere further down. */
    private fun check() {
        if (!isResting) {
            return
        }
        val api = retrofit.retrofit.create(LemmyAPI::class.java)
        ApiCall.start(api.privateMessageList(1, 1, isUnreadOnly, accessToken, null), PrivateMessage::readList,
            object : ApiCall.Listener<List<PrivateMessage>> {
                override fun onSuccess(messages: List<PrivateMessage>) {
                    if (view != null && isResting && !adapter.isUpToDate(messages.firstOrNull())) {
                        refresh()
                    }
                }

                // The next time is soon.
                override fun onFailure(failure: LoadFailure) = Unit
            })
    }

    @Subscribe
    fun onReadStateChanged(state: ReadState) {
        if (state.kind == InboxKind.MESSAGE) {
            adapter.setRead(state.id, state.isRead)
        }
    }

    @Subscribe
    fun onMessageChanged(event: PrivateMessageChangedEvent) = adapter.show(event.message)

    /** The instance leaves out the messages of blocked people. */
    @Subscribe
    fun onBlockChanged(event: BlockChangedEvent) = refresh()

    // What the rows and the menu ask for

    override fun open(peer: BasicUserInfo) = startActivity(ConversationActivity.intent(activity, peer))

    override fun openMenu(message: PrivateMessage) = MessageMenuBottomSheetFragment.show(childFragmentManager, message)

    override fun findMessage(id: Int): PrivateMessage? = adapter.findMessage(id)
}
