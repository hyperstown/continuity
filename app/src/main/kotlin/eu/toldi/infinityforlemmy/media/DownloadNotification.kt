package eu.toldi.infinityforlemmy.media

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.Worker
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.utils.DownloadFileName
import java.util.UUID
import java.util.concurrent.ExecutionException

/** What the user sees about one download. */
@SuppressLint("MissingPermission")
internal class DownloadNotification(private val context: Context, private val work: UUID, private val color: Int, private val fileName: String) {
    companion object {
        private const val CHANNEL = "downloads"
        /** Android takes away the notification with the progress, so the last one has to be another. */
        private const val RESULT = "download"

        fun cancelResult(context: Context, id: Int) = NotificationManagerCompat.from(context).cancel(RESULT, id)
    }

    private val manager = NotificationManagerCompat.from(context)
    private val id = work.hashCode()
    private var isInForeground = false

    val isAllowed get() = manager.areNotificationsEnabled()

    init {
        manager.createNotificationChannel(NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.downloads)).build())
        // There was one for each kind of file.
        listOf("download_image", "download_gif", "download_video").forEach(manager::deleteNotificationChannel)
    }

    private fun build(title: String) = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(color)
        .setContentTitle(title)

    /** @param size negative if it is unknown */
    fun showProgress(worker: Worker, copied: Long, size: Long) {
        val percent = if (size > 0) (100 * copied / size).toInt() else 0
        val text = Formatter.formatShortFileSize(context, copied) + if (size > 0) " / " + Formatter.formatShortFileSize(context, size) else ""
        val notification = build(fileName)
            .setContentText(text)
            .setProgress(100, percent, size <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, context.getString(R.string.cancel), WorkManager.getInstance(context).createCancelPendingIntent(work))
            .build()
        if (!isInForeground) {
            isInForeground = true
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            try {
                // Android does not stop it then, however long it takes.
                worker.setForegroundAsync(ForegroundInfo(id, notification, type)).get()
            } catch (e: ExecutionException) {
                // The user has left the app before this. It goes on for some minutes.
            }
        }
        manager.notify(id, notification)
    }

    /** @param file where other apps find it, or null if they do not */
    fun showSuccess(name: DownloadFileName, file: Uri?) {
        val notification = build(name.name).setContentText(context.getString(R.string.downloading_media_finished)).setAutoCancel(true)
        if (file != null) {
            val open = Intent(Intent.ACTION_VIEW).setDataAndType(file, name.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val share = Intent(Intent.ACTION_SEND).setType(name.mimeType).putExtra(Intent.EXTRA_STREAM, file)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val delete = Intent(DownloadReceiver.DELETE).setClass(context, DownloadReceiver::class.java).setData(file)
                .putExtra(DownloadReceiver.ID, id)
            notification.setContentIntent(openLater(open))
                .addAction(0, context.getString(R.string.share), openLater(Intent.createChooser(share, context.getString(R.string.share))))
                .addAction(0, context.getString(R.string.delete), sendLater(delete))
        }
        showResult(notification)
    }

    fun showFailure(text: Int, download: Data) {
        val retry = Intent(DownloadReceiver.RETRY).setClass(context, DownloadReceiver::class.java)
            .putExtra(DownloadReceiver.ID, id).putExtra(DownloadReceiver.DOWNLOAD, download.toByteArray())
        showResult(build(fileName)
            .setContentText(context.getString(text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(text)))
            .addAction(0, context.getString(R.string.retry), sendLater(retry)))
    }

    fun cancel() = manager.cancel(id)

    private fun showResult(notification: NotificationCompat.Builder) {
        cancel()
        manager.notify(RESULT, id, notification.build())
    }

    // The number keeps the intents of the downloads apart.
    private fun openLater(intent: Intent) =
        PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun sendLater(intent: Intent) =
        PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
