package eu.toldi.infinityforlemmy.inbox

import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.ListingViewModel
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.user.BasicUserInfo

/**
 * What the user has written with one person.
 *
 * @property unread the ids of the messages that the user has not read
 */
class Conversation(val peer: BasicUserInfo, var newest: PrivateMessage, val unread: MutableSet<Int>)

/** Finds the conversations of an account. The instance only has a list of all messages, with the newest first. */
class ConversationLoader(
    private val api: LemmyAPI,
    private val account: String?,
    private val token: String?,
    private val isUnreadOnly: Boolean,
) : ListingViewModel.Pages<Conversation> {
    private companion object {
        /** As many as an instance hands out at once. */
        const val PAGE_SIZE = 50
        /** After so many pages without another conversation, there is hardly one left to find. */
        const val MAX_VAIN_PAGES = 10
    }

    private val unread = HashMap<Int, MutableSet<Int>>()
    private val known = HashSet<Int>()
    private var pages = 0

    override fun loadNext(listener: ApiCall.Listener<ListingViewModel.Page<Conversation>>) {
        if (pages > 0) {
            loadNext(0, listener)
            return
        }
        // An unread message can be far behind the newest one of its conversation.
        request(1, true, listener) { messages ->
            unread.clear()
            messages.forEach { unread.getOrPut(it.peerOf(account).id) { mutableSetOf() } += it.id }
            if (isUnreadOnly) {
                pages = 1
                handOut(messages, 0, listener)
            } else {
                loadNext(0, listener)
            }
        }
    }

    /** @param vain how many pages before had no other conversation */
    private fun loadNext(vain: Int, listener: ApiCall.Listener<ListingViewModel.Page<Conversation>>) =
        request(pages + 1, isUnreadOnly, listener) { messages ->
            pages++
            handOut(messages, vain, listener)
        }

    private fun handOut(messages: List<PrivateMessage>, vain: Int, listener: ApiCall.Listener<ListingViewModel.Page<Conversation>>) {
        val found = messages.filter { known.add(it.peerOf(account).id) }.map { newest ->
            val peer = newest.peerOf(account)
            Conversation(peer, newest, unread.getOrPut(peer.id) { mutableSetOf() })
        }
        val isLast = messages.size < PAGE_SIZE || found.isEmpty() && vain == MAX_VAIN_PAGES
        if (found.isEmpty() && !isLast) {
            loadNext(vain + 1, listener)
        } else {
            listener.onSuccess(ListingViewModel.Page(found, isLast))
        }
    }

    private fun request(page: Int, isUnreadOnly: Boolean, listener: ApiCall.Listener<*>, onSuccess: (List<PrivateMessage>) -> Unit) =
        ApiCall.start(api.privateMessageList(page, PAGE_SIZE, isUnreadOnly, token, null), PrivateMessage::readList,
            object : ApiCall.Listener<List<PrivateMessage>> {
                override fun onSuccess(messages: List<PrivateMessage>) = onSuccess.invoke(messages)

                override fun onFailure(failure: LoadFailure) = listener.onFailure(failure)
            })
}
