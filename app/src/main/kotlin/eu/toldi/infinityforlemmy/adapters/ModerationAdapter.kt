package eu.toldi.infinityforlemmy.adapters

import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ItemModerationBinding
import eu.toldi.infinityforlemmy.markdown.LemmyMarkdown
import eu.toldi.infinityforlemmy.moderation.Application
import eu.toldi.infinityforlemmy.moderation.BannedPerson
import eu.toldi.infinityforlemmy.moderation.LogEntry
import eu.toldi.infinityforlemmy.moderation.ModerationEntry
import eu.toldi.infinityforlemmy.moderation.Report
import eu.toldi.infinityforlemmy.moderation.Vote
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.TimeWriter

/**
 * The rows of the lists for moderators.
 *
 * @param isShortened whether to leave the end of a long text to the screen that a tap opens
 */
class ModerationAdapter(
    activity: BaseActivity, theme: CustomThemeWrapper, settings: SharedPreferences, private val isShortened: Boolean,
    private val listener: Listener, retryLoadingMore: Runnable,
) : ListingAdapter<ModerationEntry, ModerationAdapter.Row>(Differences, activity, theme, R.string.moderation_retry, retryLoadingMore) {
    interface Listener {
        fun open(entry: ModerationEntry)

        /** Called for the button of a row, which only reports and banned people have. */
        fun decide(entry: ModerationEntry)
    }

    class Row(val views: ItemModerationBinding) : RecyclerView.ViewHolder(views.root)

    private val times = TimeWriter(activity, settings)
    /** For what is still to come. */
    private val dates = TimeWriter(activity, false,
        settings.getString(SharedPreferencesUtils.TIME_FORMAT_KEY, SharedPreferencesUtils.TIME_FORMAT_DEFAULT_VALUE)!!)

    private companion object {
        /** Of a long comment. */
        const val MAX_LINES = 8
    }

    private object Differences : DiffUtil.ItemCallback<ModerationEntry>() {
        override fun areItemsTheSame(entry: ModerationEntry, newer: ModerationEntry) =
            entry.id == newer.id && (entry as? LogEntry)?.action == (newer as? LogEntry)?.action

        override fun areContentsTheSame(entry: ModerationEntry, newer: ModerationEntry) = false
    }

    /**
     * What a row says, from the top to the bottom. Empty texts are left out.
     *
     * @property heading what was done
     * @property title what it is about
     */
    private class Texts(val heading: String, val title: String, val detail: String, vararg val info: String)

    override fun createItem(inflater: LayoutInflater, parent: ViewGroup, type: Int): Row {
        val views = ItemModerationBinding.inflate(inflater, parent, false)
        views.title.setTextColor(theme.primaryTextColor)
        views.detail.setTextColor(theme.primaryTextColor)
        views.heading.setTextColor(theme.secondaryTextColor)
        views.info.setTextColor(theme.secondaryTextColor)
        views.icon.imageTintList = ColorStateList.valueOf(theme.primaryIconColor)
        activity.typeface?.let { typeface ->
            listOf(views.heading, views.title, views.detail, views.info).forEach { it.typeface = typeface }
        }
        return Row(views)
    }

    override fun bindItem(row: Row, entry: ModerationEntry) {
        val views = row.views
        val texts = describe(entry)
        show(views.heading, texts.heading)
        show(views.title, texts.title)
        show(views.detail, texts.detail)
        show(views.info, texts.info.filter(String::isNotEmpty).joinToString("\n"))
        val icon = getIcon(entry)
        views.icon.isVisible = icon != 0
        views.icon.setImageResource(icon)
        showButton(views, entry)
        val canBeOpened = canBeOpened(entry)
        views.title.maxLines = if (isShortened && canBeOpened) MAX_LINES else Int.MAX_VALUE
        views.root.setOnClickListener { listener.open(entry) }
        views.root.isClickable = canBeOpened
    }

    /** Whether there is more to see than the row shows. */
    private fun canBeOpened(entry: ModerationEntry) = when (entry) {
        is Report -> entry.postId > 0
        is LogEntry -> entry.postId > 0 || entry.person.isNotEmpty() || entry.community.isNotEmpty()
        else -> true
    }

    /** Shows what has changed about an entry. */
    fun show(entry: ModerationEntry) {
        val position = currentList?.indexOf(entry) ?: -1
        if (position >= 0) {
            notifyItemChanged(position)
        }
    }

    private fun show(view: TextView, text: String) {
        view.isVisible = text.isNotEmpty()
        view.text = text
    }

    @DrawableRes
    private fun getIcon(entry: ModerationEntry) = when (entry) {
        is LogEntry -> entry.action.icon
        is Vote -> if (entry.isUp) R.drawable.ic_upvote_24dp else R.drawable.ic_downvote_24dp
        else -> 0
    }

    private fun showButton(views: ItemModerationBinding, entry: ModerationEntry) {
        val isMarked = entry is Report && entry.isResolved
        val text = when {
            entry is Report -> if (entry.isResolved) R.string.reopen_report else R.string.resolve_report
            entry is BannedPerson && entry.isBanned -> R.string.admin_unban_person
            else -> 0
        }
        views.button.isVisible = text != 0
        if (text != 0) {
            views.button.setImageResource(if (entry is Report) R.drawable.ic_check_circle_toolbar_24dp else R.drawable.ic_undo_24dp)
            views.button.imageTintList = ColorStateList.valueOf(if (isMarked) theme.colorAccent else theme.primaryIconColor)
            views.button.contentDescription = activity.getString(text)
            TooltipCompat.setTooltipText(views.button, views.button.contentDescription)
            views.button.setOnClickListener { listener.decide(entry) }
        }
    }

    private fun describe(entry: ModerationEntry) = when (entry) {
        is Report -> Texts("", LemmyMarkdown.toPlainText(entry.text), entry.reason,
            join(getString(R.string.report_by, entry.reporter), times.write(entry.time)),
            join(entry.author, entry.community),
            when {
                !entry.isResolved -> ""
                entry.resolver.isEmpty() -> getString(R.string.report_resolved)
                else -> getString(R.string.report_resolved_by, entry.resolver)
            })
        is Application -> Texts("", entry.applicant, entry.answer,
            join(entry.email, times.write(entry.time)),
            if (entry.isDecided) getString(if (entry.isAccepted) R.string.application_approved_by else R.string.application_denied_by, entry.admin) else "",
            entry.denial)
        is BannedPerson -> Texts("", entry.name, "", when {
            !entry.isBanned -> getString(R.string.log_unban)
            entry.end > 0 -> getString(R.string.admin_banned_until, dates.write(entry.end))
            else -> getString(R.string.admin_banned_permanently)
        })
        is Vote -> Texts("", entry.voter, "")
        is LogEntry -> {
            // The community and the person can be what it is all about, or say more about the post or the comment.
            val subject = LemmyMarkdown.toPlainText(entry.text).ifEmpty { entry.person }.ifEmpty { entry.community }
            Texts(getString(entry.action.getText(entry.isUndoing)), subject, entry.reason,
                join(entry.person.takeIf { it != subject }.orEmpty(), entry.community.takeIf { it != subject }.orEmpty()),
                if (entry.end > 0 && !entry.isUndoing) getString(R.string.admin_banned_until, dates.write(entry.end)) else "",
                join(entry.moderator, times.write(entry.time)))
        }
    }

    private fun getString(text: Int, vararg values: String) = activity.getString(text, *values)

    private fun join(vararg texts: String) = texts.filter(String::isNotEmpty).joinToString(" · ")
}
