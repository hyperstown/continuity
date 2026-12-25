package eu.toldi.infinityforlemmy.media

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.utils.MediaKind
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils

/** Saves media on the device, for which the app does not have to stay open. */
object Downloads {
    internal const val ADDRESS = "address"
    internal const val KIND = "kind"
    internal const val FILE_NAME = "file_name"
    internal const val COMMUNITY = "community"
    internal const val IS_NSFW = "is_nsfw"

    /** Before Android 10, apps have to ask the user for the device's own folders. */
    fun needsPermission(context: Context, settings: SharedPreferences, media: Media, isNsfw: Boolean): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && getFolder(settings, media.kind, isNsfw) == null
                && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    /** @param community the name of the one that has the post, which can have a folder of its own */
    fun start(context: Context, media: Media, community: String?, isNsfw: Boolean) = start(context, Data.Builder()
        .putString(ADDRESS, media.address)
        .putString(KIND, media.kind.name)
        .putString(FILE_NAME, media.fileName)
        .putString(COMMUNITY, community)
        .putBoolean(IS_NSFW, isNsfw)
        .build())

    internal fun start(context: Context, download: Data) {
        val request = OneTimeWorkRequest.Builder(DownloadWorker::class.java).setInputData(download).build()
        // A second tap while it runs changes nothing.
        WorkManager.getInstance(context).enqueueUniqueWork("download " + download.getString(ADDRESS), ExistingWorkPolicy.KEEP, request)
        val hasNotifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
        Toast.makeText(context, if (hasNotifications) R.string.download_started else R.string.downloading, Toast.LENGTH_SHORT).show()
    }

    /** The folder that the user has chosen for such files, or null. */
    internal fun getFolder(settings: SharedPreferences, kind: MediaKind, isNsfw: Boolean): Uri? {
        val key = when {
            isNsfw && settings.getBoolean(SharedPreferencesUtils.SAVE_NSFW_MEDIA_IN_DIFFERENT_FOLDER, false) -> SharedPreferencesUtils.NSFW_DOWNLOAD_LOCATION
            kind == MediaKind.VIDEO -> SharedPreferencesUtils.VIDEO_DOWNLOAD_LOCATION
            kind == MediaKind.GIF -> SharedPreferencesUtils.GIF_DOWNLOAD_LOCATION
            else -> SharedPreferencesUtils.IMAGE_DOWNLOAD_LOCATION
        }
        return settings.getString(key, null)?.takeIf { it.isNotEmpty() }?.let(Uri::parse)
    }
}
