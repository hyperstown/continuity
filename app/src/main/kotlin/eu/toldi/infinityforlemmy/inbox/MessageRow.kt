package eu.toldi.infinityforlemmy.inbox

import android.content.SharedPreferences
import android.graphics.Typeface
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.databinding.ItemMessageBinding
import eu.toldi.infinityforlemmy.markdown.LemmyMarkdown
import eu.toldi.infinityforlemmy.markdown.RowMarkdown
import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.user.NameWriter
import eu.toldi.infinityforlemmy.utils.TimeWriter
import eu.toldi.infinityforlemmy.utils.Utils

/**
 * What the rows for private messages in a list share.
 *
 * @param settings those for comments, which messages look like
 * @param account the full name of the user's account
 */
class MessageRows(
    internal val activity: BaseActivity,
    glide: RequestManager,
    val settings: CommentSettings,
    internal val account: String?,
    internal val listener: Listener,
) {
    interface Listener {
        /** Shows the conversation with this person. */
        fun open(peer: BasicUserInfo)

        /** Everything that can be done with the message, or with the conversation that it stands for. */
        fun openMenu(message: PrivateMessage)
    }

    internal val names = NameWriter(activity, settings.displayNames, settings.hideInstances)
    internal val markdown = RowMarkdown(activity, glide, activity.customThemeWrapper.commentColor, settings.picturesAsLinks)
    internal val times = TimeWriter(activity, settings.elapsedTime, settings.timeFormat)
}

/** A private message in the inbox, or the newest one of a conversation. */
class MessageRow private constructor(private val rows: MessageRows, private val views: ItemMessageBinding) :
    RecyclerView.ViewHolder(views.root) {

    constructor(rows: MessageRows, parent: ViewGroup) :
            this(rows, ItemMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    private val activity = rows.activity
    private val theme = activity.customThemeWrapper
    private var message: PrivateMessage? = null

    init {
        for (view in listOf(views.messageReason, views.messageTime)) {
            view.setTextColor(theme.secondaryTextColor)
            activity.typeface?.let(view::setTypeface)
        }
        views.messageText.setTextColor(theme.commentColor)
        activity.contentTypeface?.let(views.messageText::setTypeface)
        itemView.setOnClickListener { message?.let { rows.listener.open(it.peerOf(rows.account)) } }
        itemView.setOnLongClickListener {
            message?.let(rows.listener::openMenu)
            true
        }
    }

    /** Shows a message that the user has got. */
    fun bind(message: PrivateMessage, isUnread: Boolean) {
        show(message, isUnread)
        views.messageReason.text = describeReason(isUnread)
        rows.markdown.show(views.messageText, message.text, false)
        // Links still work, but a tap next to them belongs to the whole row.
        views.messageText.isClickable = false
        views.messageText.isLongClickable = false
    }

    private fun describeReason(isUnread: Boolean): String {
        val reason = activity.getString(R.string.inbox_message)
        views.messageReason.contentDescription = if (isUnread) activity.getString(R.string.inbox_unread, reason) else null
        return reason
    }

    /** Shows a conversation. */
    fun bind(conversation: Conversation) {
        val message = conversation.newest
        val isUnread = conversation.unread.isNotEmpty()
        show(message, isUnread)
        views.messageReason.isVisible = false
        // The one before it takes its place when the list is loaded again.
        val text = if (message.isDeleted) activity.getString(R.string.deleted_by_creator) else summarize(message.text)
        views.messageText.text = if (message.isBy(rows.account)) activity.getString(R.string.message_by_you, text) else text
        views.messageText.maxLines = 2
        views.messageText.ellipsize = TextUtils.TruncateAt.END
        views.messagePerson.contentDescription =
            if (isUnread) activity.getString(R.string.inbox_unread, views.messagePerson.text) else null
    }

    /** The text in one line, without what shapes it. */
    private fun summarize(markdown: String) = LemmyMarkdown.toPreviewText(markdown).ifEmpty { markdown }.replace(Regex("\\s+"), " ")

    private fun show(message: PrivateMessage, isUnread: Boolean) {
        this.message = message
        val peer = message.peerOf(rows.account)
        itemView.setBackgroundColor(if (isUnread) theme.unreadMessageBackgroundColor else theme.commentBackgroundColor)
        Utils.showIcon(views.messageIcon, peer.avatar)
        rows.names.writeAuthor(views.messagePerson, peer.displayName, peer.qualifiedName, emptyList(), isBot = false, isBanned = false)
        views.messagePerson.setTypeface(activity.typeface, if (isUnread) Typeface.BOLD else Typeface.NORMAL)
        views.messageTime.text = rows.times.write(message.published)
    }
}
