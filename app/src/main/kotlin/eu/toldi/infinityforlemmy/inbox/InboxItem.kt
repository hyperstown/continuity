package eu.toldi.infinityforlemmy.inbox

import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.row.CommentPlace

/**
 * Something that the user has got. What it shows can change, for example when the user reads it.
 *
 * @property id only things of the same [kind] have different ones
 * @property time when it came
 */
sealed class InboxItem(val kind: InboxKind, val id: Int, val time: Long, var isRead: Boolean) {
    /** A comment that answers the user or names them. */
    class Notice(kind: InboxKind, id: Int, time: Long, isRead: Boolean, override var comment: Comment) :
        InboxItem(kind, id, time, isRead), CommentPlace {
        /** Says why the user has got it. */
        @get:StringRes
        val reason: Int
            get() = when {
                kind == InboxKind.MENTION -> R.string.inbox_mention
                comment.parentId == null -> R.string.inbox_reply_to_post
                else -> R.string.inbox_reply_to_comment
            }
    }

    class Message(var message: PrivateMessage) : InboxItem(InboxKind.MESSAGE, message.id, message.published, message.isRead)

    fun isSameAs(other: InboxItem) = kind == other.kind && id == other.id

    fun hasSameContent(other: InboxItem): Boolean = isRead == other.isRead && when (this) {
        is Notice -> comment == (other as? Notice)?.comment
        is Message -> message == (other as? Message)?.message
    }
}
