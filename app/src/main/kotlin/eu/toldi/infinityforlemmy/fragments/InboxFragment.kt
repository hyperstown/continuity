package eu.toldi.infinityforlemmy.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.AppComponent
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.SortType
import eu.toldi.infinityforlemmy.activities.ConversationActivity
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.ListingViewModel
import eu.toldi.infinityforlemmy.bottomsheetfragments.MessageMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.row.CommentRows
import eu.toldi.infinityforlemmy.events.CommentSentEvent
import eu.toldi.infinityforlemmy.events.PrivateMessageChangedEvent
import eu.toldi.infinityforlemmy.inbox.InboxAdapter
import eu.toldi.infinityforlemmy.inbox.InboxItem
import eu.toldi.infinityforlemmy.inbox.InboxKind
import eu.toldi.infinityforlemmy.inbox.InboxLoader
import eu.toldi.infinityforlemmy.inbox.MessageActions
import eu.toldi.infinityforlemmy.inbox.MessageRows
import eu.toldi.infinityforlemmy.inbox.PrivateMessage
import eu.toldi.infinityforlemmy.inbox.ReadMarker
import eu.toldi.infinityforlemmy.inbox.ReadState
import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.Subscribe

/** What the current account has got: replies, mentions, private messages, or all of them in one list. */
class InboxFragment : CommentPlacesFragment<InboxItem>(), MessageRows.Listener, MessageMenuBottomSheetFragment.Host {
    companion object {
        private const val KINDS = "kinds"

        fun newInstance(vararg kinds: InboxKind) = InboxFragment().apply {
            arguments = Bundle().apply { putStringArray(KINDS, kinds.map { it.name }.toTypedArray()) }
        }
    }

    override lateinit var messageActions: MessageActions
        private set

    override val place = CommentRows.Place.LIST

    private lateinit var marker: ReadMarker
    private lateinit var adapter: InboxAdapter

    override fun inject(component: AppComponent) = component.inject(this)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        messageActions = MessageActions(activity)
        marker = ReadMarker(activity)
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun createModel(sortType: SortType): ListingViewModel<InboxItem> {
        val kinds = requireArguments().getStringArray(KINDS)!!.map(InboxKind::valueOf)
        val api = retrofit.retrofit.create(LemmyAPI::class.java)
        val account = accountName
        val token = accessToken
        val settings = settings
        return ListingViewModel.of(this, {
            InboxLoader(api, account, token, kinds, settings.getBoolean(SharedPreferencesUtils.INBOX_UNREAD_ONLY, false))
        }, sortType)
    }

    override fun createAdapter(rows: CommentRows, glide: RequestManager, retryLoadingMore: Runnable): InboxAdapter {
        adapter = InboxAdapter(rows, MessageRows(activity, glide, rows.settings, accountName, this), retryLoadingMore)
        return adapter
    }

    override fun getEmptyText() = if (settings.getBoolean(SharedPreferencesUtils.INBOX_UNREAD_ONLY, false)) R.string.inbox_nothing_unread
        else R.string.inbox_empty

    override fun getFailureText() = R.string.load_messages_failed

    // Read or not

    @Subscribe
    fun onReadStateChanged(state: ReadState) = adapter.setRead(state)

    /** An answer makes the instance mark as read what it answers. */
    @Subscribe
    fun onCommentSent(event: CommentSentEvent) {
        val answered = event.comment.parentId
        if (answered != null && event.comment.isBy(accountName)) {
            adapter.findNotices(answered).forEach { marker.show(ReadState(it.kind, it.id, true)) }
        }
    }

    override fun open(comment: Comment) {
        setRead(comment, true)
        super.open(comment)
    }

    /** There is nothing to fold, so this is the other thing that puts a comment aside. */
    override fun toggle(comment: Comment) = setRead(comment, isUnread(comment))

    override fun isUnread(comment: Comment) = adapter.findNotices(comment.id).any { !it.isRead }

    override fun setRead(comment: Comment, isRead: Boolean) {
        for (notice in adapter.findNotices(comment.id)) {
            if (notice.isRead != isRead) {
                marker.mark(notice.kind, notice.id, isRead)
            }
        }
    }

    // Private messages

    @Subscribe
    fun onMessageChanged(event: PrivateMessageChangedEvent) = adapter.show(event.message)

    /** The messages are marked as read as soon as they are there. */
    override fun open(peer: BasicUserInfo) = startActivity(ConversationActivity.intent(activity, peer))

    override fun openMenu(message: PrivateMessage) = MessageMenuBottomSheetFragment.show(childFragmentManager, message)

    override fun findMessage(id: Int): PrivateMessage? = adapter.findMessage(id)

    override fun isUnread(message: PrivateMessage) = adapter.isUnread(message)

    override fun setRead(message: PrivateMessage, isRead: Boolean) = marker.mark(InboxKind.MESSAGE, message.id, isRead)
}
