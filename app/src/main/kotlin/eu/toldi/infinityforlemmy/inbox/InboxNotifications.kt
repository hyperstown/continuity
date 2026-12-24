package eu.toldi.infinityforlemmy.inbox

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.notification.StatusBarNotification
import androidx.annotation.ColorInt
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import eu.toldi.infinityforlemmy.BuildConfig
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.AccountGate
import eu.toldi.infinityforlemmy.activities.ConversationActivity
import eu.toldi.infinityforlemmy.activities.InboxActivity
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity
import eu.toldi.infinityforlemmy.markdown.LemmyMarkdown

/** Android's notifications about what accounts have got: for each account one per thing, and one that stands for all of them. */
class InboxNotifications(private val context: Context) {
    private companion object {
        const val CHANNEL = "new_messages"
        /** So many show up one by one. */
        const val MAX_COUNT = 20
        const val SUMMARY_ID = 0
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
        val lines = NotificationCompat.InboxStyle().setSummaryText(account)
        // The last one is on top.
        for (item in news.take(MAX_COUNT).asReversed()) {
            manager.notify(tag(account, item.kind), item.id, create(account, item, color).build())
        }
        for (item in news) {
            lines.addLine("${nameSender(item)} ${readText(item)}")
        }
        val title = context.getString(R.string.notification_new_messages, news.size)
        val kind = news.map { it.kind }.distinct().singleOrNull()
        manager.notify(account, SUMMARY_ID, create(account, color, InboxActivity.intent(context, kind), account)
            .setContentTitle(account)
            // Android 6 does not show the lines.
            .setContentText(title)
            .setStyle(lines.setBigContentTitle(title))
            .setGroupSummary(true)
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

    private fun cancel(account: String, isMeant: (StatusBarNotification) -> Boolean) {
        val tags = InboxKind.values().map { tag(account, it) }
        val (gone, left) = shown.filter { it.tag in tags }.partition(isMeant)
        gone.forEach { manager.cancel(it.tag, it.id) }
        if (left.isEmpty()) {
            // Android leaves the one that stands for all of them.
            manager.cancel(account, SUMMARY_ID)
        }
    }
}
