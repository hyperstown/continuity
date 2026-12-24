package eu.toldi.infinityforlemmy.inbox

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.comment.row.CommentPlacesAdapter
import eu.toldi.infinityforlemmy.comment.row.CommentRow
import eu.toldi.infinityforlemmy.comment.row.CommentRows

/** What the user has got, in one list. */
class InboxAdapter(rows: CommentRows, private val messageRows: MessageRows, retryLoadingMore: Runnable) :
    CommentPlacesAdapter<InboxItem>(rows, COMPARISON, R.string.load_messages_failed, retryLoadingMore) {

    override fun getItemType(item: InboxItem) = if (item is InboxItem.Message) MESSAGE else NOTICE

    override fun createItem(inflater: LayoutInflater, parent: ViewGroup, type: Int) =
        if (type == MESSAGE) MessageRow(messageRows, parent) else CommentRow(rows, parent)

    override fun bindItem(row: RecyclerView.ViewHolder, item: InboxItem) = when (item) {
        is InboxItem.Message -> (row as MessageRow).bind(item.message, !item.isRead)
        is InboxItem.Notice -> (row as CommentRow).bind(item.comment, item.reason, !item.isRead)
    }

    fun setRead(state: ReadState) = change({ it.kind == state.kind && it.id == state.id }) { it.isRead = state.isRead }

    fun isUnread(message: PrivateMessage) = currentList.orEmpty().any { it is InboxItem.Message && it.id == message.id && !it.isRead }

    /** Shows the new state of a message if the list has it. */
    fun show(message: PrivateMessage) = change({ it is InboxItem.Message && it.id == message.id }) {
        (it as InboxItem.Message).message = message
    }

    fun findMessage(id: Int): PrivateMessage? =
        currentList?.firstNotNullOfOrNull { (it as? InboxItem.Message)?.message?.takeIf { message -> message.id == id } }

    /** Everything that has brought the comment here: somebody can answer the user and name them, too. */
    fun findNotices(comment: Int): List<InboxItem.Notice> =
        currentList.orEmpty().filterIsInstance<InboxItem.Notice>().filter { it.comment.id == comment }

    private companion object {
        const val NOTICE = 0
        const val MESSAGE = 1

        val COMPARISON = object : DiffUtil.ItemCallback<InboxItem>() {
            override fun areItemsTheSame(old: InboxItem, new: InboxItem) = old.isSameAs(new)

            override fun areContentsTheSame(old: InboxItem, new: InboxItem) = old.hasSameContent(new)
        }
    }
}
