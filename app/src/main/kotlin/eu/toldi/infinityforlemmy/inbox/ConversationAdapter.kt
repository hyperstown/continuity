package eu.toldi.infinityforlemmy.inbox

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.databinding.ItemConversationNoticeBinding
import eu.toldi.infinityforlemmy.databinding.ItemPrivateMessageBinding
import eu.toldi.infinityforlemmy.inbox.ConversationModel.Line
import eu.toldi.infinityforlemmy.markdown.RowMarkdown
import eu.toldi.infinityforlemmy.utils.TimeWriter

/** The messages of a conversation, from the bottom to the top. */
class ConversationAdapter(
    private val activity: BaseActivity,
    private val glide: RequestManager,
    val settings: CommentSettings,
    colors: Map<MessageSide, MessageColor>,
    /** The full name of the user's account. */
    private val account: String?,
    private val listener: Listener,
) : ListAdapter<Line, RecyclerView.ViewHolder>(COMPARISON) {
    interface Listener {
        /** Loads what is missing at the top. */
        fun loadOlder()

        /** Everything that can be done with the message. */
        fun openMenu(message: PrivateMessage)
    }

    private val theme = activity.customThemeWrapper
    var colors = colors
        set(value) {
            if (value != field) {
                field = value
                texts = createTexts()
                notifyItemRangeChanged(0, itemCount, CHANGE)
            }
        }
    private var texts = createTexts()
    private val times = TimeWriter(activity, settings.elapsedTime, settings.timeFormat)
    private var list: RecyclerView? = null

    init {
        // A list that has nothing to show yet would forget where the user was.
        stateRestorationPolicy = StateRestorationPolicy.PREVENT
    }

    /** Links are only underlined, because their own colour could hardly be read on that of a message. */
    private fun createTexts() =
        colors.mapValues { (_, color) -> RowMarkdown(activity, glide, color.text, settings.picturesAsLinks, linkColor = color.text) }

    override fun onCurrentListChanged(previousList: List<Line>, currentList: List<Line>) {
        if (currentList.any { it is Line.Message }) {
            stateRestorationPolicy = StateRestorationPolicy.ALLOW
        }
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        list = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        list = null
    }

    override fun getItemViewType(position: Int) = if (getItem(position) is Line.Message) MESSAGE else NOTICE

    override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (type == MESSAGE) MessageRow(ItemPrivateMessageBinding.inflate(inflater, parent, false))
            else NoticeRow(ItemConversationNoticeBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(row: RecyclerView.ViewHolder, position: Int) = when (val line = getItem(position)) {
        is Line.Message -> (row as MessageRow).bind(line)
        else -> (row as NoticeRow).bind(line)
    }

    private inner class MessageRow(private val views: ItemPrivateMessageBinding) : RecyclerView.ViewHolder(views.root) {
        private var message: PrivateMessage? = null

        init {
            views.messageInfo.setTextColor(theme.secondaryTextColor)
            activity.typeface?.let(views.messageInfo::setTypeface)
            itemView.setOnClickListener { message?.let(listener::openMenu) }
            itemView.setOnLongClickListener { itemView.performClick() }
        }

        fun bind(line: Line.Message) {
            val message = line.message
            val isOwn = message.isBy(account)
            val side = if (isOwn) MessageSide.OWN else MessageSide.OTHER
            this.message = message
            views.spaceBefore.isVisible = isOwn
            views.spaceAfter.isVisible = !isOwn
            views.message.gravity = if (isOwn) Gravity.END else Gravity.START
            views.messageText.backgroundTintList = ColorStateList.valueOf(colors.getValue(side).background)
            // Only the user themselves can still see a deleted message, to bring it back.
            val text = if (message.isDeleted) "*${activity.getString(R.string.deleted_by_creator)}*" else message.text
            texts.getValue(side).show(views.messageText, text, false)
            // Links still work, but a tap next to them belongs to the whole row.
            views.messageText.isClickable = false
            views.messageText.isLongClickable = false
            views.messageInfo.isVisible = line.hasInfo || message.edited > 0
            val written = times.write(message.published)
            views.messageInfo.text = if (message.edited > 0) activity.getString(R.string.time_and_edited, written) else written
        }
    }

    private inner class NoticeRow(private val views: ItemConversationNoticeBinding) : RecyclerView.ViewHolder(views.root) {
        init {
            views.noticeProgress.setIndicatorColor(theme.colorAccent)
            views.noticeText.setTextColor(theme.secondaryTextColor)
            views.noticeRetry.setTextColor(theme.colorAccent)
            views.noticeRetry.setOnClickListener { listener.loadOlder() }
            activity.typeface?.let {
                views.noticeText.setTypeface(it)
                views.noticeRetry.setTypeface(it)
            }
        }

        fun bind(line: Line) {
            views.noticeProgress.isVisible = line is Line.Older
            views.noticeRetry.isVisible = line is Line.Failed
            views.noticeText.isVisible = line !is Line.Older
            views.noticeText.text = when (line) {
                is Line.Failed -> line.failure.describe(activity)
                is Line.None -> activity.getString(R.string.conversation_empty)
                else -> null
            }
            if (line is Line.Older && !line.isLoading) {
                // The list must not change while it scrolls.
                list?.post(listener::loadOlder)
            }
        }
    }

    private companion object {
        const val MESSAGE = 0
        const val NOTICE = 1

        /** Marks a change of a line, so that its row stays. */
        val CHANGE = Any()

        val COMPARISON = object : DiffUtil.ItemCallback<Line>() {
            override fun areItemsTheSame(old: Line, new: Line) =
                if (old is Line.Message && new is Line.Message) old.message.id == new.message.id
                else old !is Line.Message && new !is Line.Message

            override fun areContentsTheSame(old: Line, new: Line) = old == new

            override fun getChangePayload(old: Line, new: Line) = CHANGE
        }
    }
}
