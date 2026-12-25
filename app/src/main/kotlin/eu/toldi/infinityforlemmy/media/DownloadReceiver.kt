package eu.toldi.infinityforlemmy.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Data
import java.io.FileNotFoundException
import kotlin.concurrent.thread

/** Does what the user has chosen in the notification about a download. */
class DownloadReceiver : BroadcastReceiver() {
    internal companion object {
        const val DELETE = "delete"
        const val RETRY = "retry"
        /** The number of the notification. */
        const val ID = "id"
        /** What [Downloads] needs to start again. */
        const val DOWNLOAD = "download"
    }

    override fun onReceive(context: Context, intent: Intent) {
        DownloadNotification.cancelResult(context, intent.getIntExtra(ID, 0))
        val file = intent.data
        val download = intent.getByteArrayExtra(DOWNLOAD)
        if (intent.action == RETRY && download != null) {
            Downloads.start(context, Data.fromByteArray(download))
        } else if (intent.action == DELETE && file != null) {
            val result = goAsync()
            thread {
                delete(context, file)
                result.finish()
            }
        }
    }

    private fun delete(context: Context, file: Uri) {
        try {
            if (DocumentsContract.isDocumentUri(context, file)) {
                DocumentsContract.deleteDocument(context.contentResolver, file)
            } else {
                context.contentResolver.delete(file, null, null)
            }
        } catch (e: FileNotFoundException) {
            // Something else has deleted it.
        } catch (e: SecurityException) {
            // The user has taken back what lets the app change the folder.
        } catch (e: IllegalArgumentException) {
            // Its memory card is gone.
        }
    }
}
