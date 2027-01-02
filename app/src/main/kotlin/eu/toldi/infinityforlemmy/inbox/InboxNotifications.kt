package eu.toldi.infinityforlemmy.inbox

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.ColorInt
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.bundleOf
import eu.toldi.infinityforlemmy.BuildConfig
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.AccountGate
import eu.toldi.infinityforlemmy.activities.ConversationActivity
import eu.toldi.infinityforlemmy.activities.InboxActivity
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity
import eu.toldi.infinityforlemmy.markdown.LemmyMarkdown
import java.util.Collections

/** Android's notifications about what accounts have got: for each account one per thing, and one that stands for all of them. */
class InboxNotifications(private val context: Context) {
    private companion object {
        const val CHANNEL = "new_messages"
        /** So many show up one by one, or have a line in the one for the account. */
        const val MAX_COUNT = 20
        const val SUMMARY_ID = 0
        const val EXTRA_TAGS = "tags"
        const val EXTRA_IDS = "ids"
        /** Android 6 only shows the one for the account. It drops the others, unless there is something like a watch that asks for them. */
        val SHOWS_SINGLE_ONES = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
        /** What the user has read. Android still names it for a moment, while the app already goes on with the next message. */
        val gone: MutableSet<Pair<String, Int>> = Collections.synchronizedSet(mutableSetOf())
    }

    /**
     * Something that the user is told about.
     *
     * @property tag its own notification has this tag and this number
     * @property line what the one for the account says about it
     */
    private class Thing(val tag: String, val id: Int, val line: CharSequence?) {
        val key get() = tag to id
    }

    private val manager = NotificationManagerCompat.from(context)
    private val shown get() = context.getSystemService(NotificationManager::class.java).activeNotifications

    /** Whether the user wants to see them. */
    val isAllowed get() = manager.areNotificationsEnabled()

    /** @param account a full name */
    private fun tag(account: String, kind: InboxKind) = "$account:${kind.key}"

    /**
     * @param account the full name of the account that has got them
     * @param news the newest ones first
     */
    @SuppressLint("MissingPermission") // See isAllowed.
    fun show(account: String, news: List<InboxItem>, @ColorInt color: Int) {
        manager.createNotificationChannel(NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.inbox)).build())
        // The last one is on top.
        for (item in news.take(MAX_COUNT).asReversed()) {
            manager.notify(tag(account, item.kind), item.id, create(account, item, color).build())
        }
        val things = news.map { Thing(tag(account, it.kind), it.id, "${nameSender(it)} ${readText(it)}") }
        gone -= things.map { it.key }
        // The new one for the account replaces the last one, so where there are no others, it also has to stand for what came before.
        showSummary(account, if (SHOWS_SINGLE_ONES) things else (things + findThings(account)).distinctBy { it.key }, color)
    }

    /**
     * The one for the account. It keeps what it stands for, because Android 6 has no others that would tell.
     *
     * @param things the newest ones first
     * @param time when the newest one of them has come up
     */
    @SuppressLint("MissingPermission") // See isAllowed.
    private fun showSummary(account: String, things: List<Thing>, @ColorInt color: Int, time: Long = System.currentTimeMillis()) {
        val title = context.getString(R.string.notification_new_messages, things.size)
        val lines = NotificationCompat.InboxStyle().setSummaryText(account).setBigContentTitle(title)
        things.take(MAX_COUNT).mapNotNull { it.line }.forEach(lines::addLine)
        val kind = InboxKind.values().singleOrNull { kind -> things.all { it.tag == tag(account, kind) } }
        manager.notify(account, SUMMARY_ID, create(account, color, InboxActivity.intent(context, kind), account)
            .setContentTitle(account)
            // Android 6 does not show the lines while others are above it.
            .setContentText(title)
            .setStyle(lines)
            .setWhen(time)
            .setGroupSummary(true)
            .addExtras(bundleOf(EXTRA_TAGS to things.map { it.tag }.toTypedArray(), EXTRA_IDS to things.map { it.id }.toIntArray()))
            .build())
    }

    private fun create(account: String, item: InboxItem, @ColorInt color: Int): NotificationCompat.Builder {
        val intent = when (item) {
            is InboxItem.Notice -> ViewPostDetailActivity.intent(context, item.comment)
                .putExtra(ViewPostDetailActivity.EXTRA_NOTICE_KIND, item.kind.name)
                .putExtra(ViewPostDetailActivity.EXTRA_NOTICE_ID, item.id)
            is InboxItem.Message -> ConversationActivity.intent(context, item.message.author)
        }
        val detail = when (item) {
            is InboxItem.Notice -> context.getString(item.reason)
            is InboxItem.Message -> account
        }
        val text = readText(item)
        return create(account, color, intent, "${tag(account, item.kind)}.${item.id}")
            .setContentTitle(nameSender(item))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().setSummaryText(detail).bigText(text))
    }

    /** @param name tells the intents of different notifications apart */
    private fun create(account: String, @ColorInt color: Int, intent: Intent, name: String): NotificationCompat.Builder {
        intent.setAction("${BuildConfig.APPLICATION_ID}.inbox.$name").putExtra(AccountGate.EXTRA_ACCOUNT_NAME, account)
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(color)
            .setGroup("eu.toldi.infinityforlemmy.$account")
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    }

    private fun nameSender(item: InboxItem) = when (item) {
        is InboxItem.Notice -> item.comment.author.qualifiedName
        is InboxItem.Message -> item.message.author.qualifiedName
    }

    private fun readText(item: InboxItem): String {
        val markdown = when (item) {
            is InboxItem.Notice -> item.comment.text
            is InboxItem.Message -> item.message.text
        }
        return LemmyMarkdown.toPreviewText(markdown).ifEmpty { markdown }
    }

    /** Takes back the notification about something that the user has read. */
    fun cancel(account: String, kind: InboxKind, id: Int) = cancel(account) { it.tag == tag(account, kind) && it.id == id }

    /**
     * Takes back the notifications about what the user has read elsewhere.
     *
     * @param unread the ids of everything of this kind that the account has not read
     */
    fun keepOnly(account: String, kind: InboxKind, unread: Set<Int>) = cancel(account) { it.tag == tag(account, kind) && it.id !in unread }

    fun cancelAll(account: String) = cancel(account) { true }

    private fun cancel(account: String, isMeant: (Thing) -> Boolean) {
        val (read, left) = findThings(account).partition(isMeant)
        gone += read.map { it.key }
        read.forEach { manager.cancel(it.tag, it.id) }
        if (left.isEmpty()) {
            // Android leaves the one that stands for all of them.
            manager.cancel(account, SUMMARY_ID)
        } else if (read.isNotEmpty() && !SHOWS_SINGLE_ONES) {
            findSummary(account)?.let { showSummary(account, left, it.color, it.`when`) }
        }
    }

    /** What the user is told about for this account, the newest things first where that matters. */
    private fun findThings(account: String): List<Thing> {
        val things = if (SHOWS_SINGLE_ONES) {
            val tags = InboxKind.values().map { tag(account, it) }
            shown.filter { it.tag in tags }.map { Thing(it.tag, it.id, null) }
        } else {
            findSummary(account)?.extras?.let(::readThings).orEmpty()
        }
        return things.filterNot { it.key in gone }
    }

    private fun findSummary(account: String) = shown.find { it.tag == account && it.id == SUMMARY_ID }?.notification

    /** @param extras of the notification for an account. The first things have a line there. */
    private fun readThings(extras: Bundle): List<Thing> {
        val ids = extras.getIntArray(EXTRA_IDS) ?: return emptyList()
        val lines = extras.getCharSequenceArray(NotificationCompat.EXTRA_TEXT_LINES).orEmpty()
        return extras.getStringArray(EXTRA_TAGS).orEmpty().mapIndexed { index, tag -> Thing(tag, ids[index], lines.getOrNull(index)) }
    }
}
