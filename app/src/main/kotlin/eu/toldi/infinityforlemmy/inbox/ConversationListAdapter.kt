package eu.toldi.infinityforlemmy.inbox

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.adapters.ListingAdapter

/** Conversations, each with its newest message. */
class ConversationListAdapter(val rows: MessageRows, retryLoadingMore: Runnable) : ListingAdapter<Conversation, MessageRow>(
    COMPARISON, rows.activity, rows.activity.customThemeWrapper, R.string.load_messages_failed, retryLoadingMore) {

    override fun createItem(inflater: LayoutInflater, parent: ViewGroup, type: Int) = MessageRow(rows, parent)

    override fun bindItem(row: MessageRow, conversation: Conversation) = row.bind(conversation)

    /** @param newest the newest message that the instance has, or null without any */
    fun isUpToDate(newest: PrivateMessage?): Boolean {
        val shown = currentList?.firstOrNull()?.newest
        return shown?.id == newest?.id && shown?.edited == newest?.edited
    }

    fun findMessage(id: Int): PrivateMessage? = currentList?.firstNotNullOfOrNull { it?.newest?.takeIf { newest -> newest.id == id } }

    fun setRead(message: Int, isRead: Boolean) = change({ message in it.unread || message == it.newest.id }) {
        if (isRead) it.unread -= message else it.unread += message
    }

    /** Shows the new state of a message if it is the newest one of a conversation. */
    fun show(message: PrivateMessage) = change({ it.newest.id == message.id }) { it.newest = message }

    private fun change(isMeant: (Conversation) -> Boolean, effect: (Conversation) -> Unit) {
        currentList?.forEachIndexed { position, conversation ->
            if (conversation != null && isMeant(conversation)) {
                effect(conversation)
                notifyItemChanged(position, CHANGE)
            }
        }
    }

    private companion object {
        /** Marks a change of a conversation, so that its row stays. */
        val CHANGE = Any()

        val COMPARISON = object : DiffUtil.ItemCallback<Conversation>() {
            override fun areItemsTheSame(old: Conversation, new: Conversation) = old.peer.id == new.peer.id

            override fun areContentsTheSame(old: Conversation, new: Conversation) = old.newest == new.newest && old.unread == new.unread
        }
    }
}
