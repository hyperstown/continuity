package eu.toldi.infinityforlemmy.media

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.utils.DownloadFileName
import eu.toldi.infinityforlemmy.utils.MediaKind
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ExecutionException
import javax.inject.Inject
import javax.inject.Named
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/** Saves one file. See [Downloads]. */
class DownloadWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    private companion object {
        const val NOTIFICATION_INTERVAL_MILLIS = 1000
    }

    @Inject @field:Named("glide") lateinit var client: OkHttpClient
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private val address = inputData.getString(Downloads.ADDRESS)!!
    private val kind = MediaKind.valueOf(inputData.getString(Downloads.KIND)!!)
    private val fileName = inputData.getString(Downloads.FILE_NAME)!!
    private val isNsfw = inputData.getBoolean(Downloads.IS_NSFW, false)
    private val notification: DownloadNotification
    @Volatile
    private var call: Call? = null

    init {
        (context.applicationContext as Infinity).appComponent.inject(this)
        notification = DownloadNotification(context, id, theme.colorPrimaryLightTheme, fileName)
    }

    override fun doWork(): Result {
        val problem = try {
            download()
            null
        } catch (e: DownloadTarget.FolderException) {
            R.string.downloading_image_or_gif_failed_cannot_get_destination_directory
        } catch (e: DownloadTarget.WriteException) {
            R.string.downloading_media_failed_cannot_save_to_destination_directory
        } catch (e: IOException) {
            R.string.downloading_media_failed_cannot_download_media
        }
        if (isStopped) {
            notification.cancel()
            return Result.failure()
        }
        if (problem != null) {
            notification.showFailure(problem, inputData)
        }
        if (!notification.isAllowed) {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(applicationContext, problem ?: R.string.downloading_media_finished, Toast.LENGTH_LONG).show()
            }
        }
        return if (problem == null) Result.success() else Result.failure()
    }

    override fun onStopped() {
        call?.cancel()
    }

    private fun download() {
        val known = findInCache()
        if (known != null) {
            save(readType(known), known.length(), known.inputStream())
            return
        }
        val call = client.newCall(Request.Builder().url(address).build())
        this.call = call
        call.execute().use { response ->
            val body = response.body
            val type = body?.contentType()
            // Some websites answer with a page instead of the file.
            if (!response.isSuccessful || body == null || type?.type == "text") {
                throw IOException("The answer is ${response.code} $type")
            }
            save(type?.toString(), body.contentLength(), body.byteStream())
        }
    }

    /** The user has already seen most of the pictures they save. */
    private fun findInCache(): File? {
        if (kind == MediaKind.VIDEO) {
            return null
        }
        return try {
            Glide.with(applicationContext).downloadOnly().load(address).onlyRetrieveFromCache(true).submit().get()
        } catch (e: ExecutionException) {
            null
        }
    }

    private fun readType(picture: File): String? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(picture.path, options)
        return options.outMimeType
    }

    /** @param type what the file is, if that is known */
    private fun save(type: String?, size: Long, input: InputStream) {
        val name = DownloadFileName.resolve(fileName, when (kind) {
            MediaKind.VIDEO -> "video/mp4"
            MediaKind.GIF -> "image/gif"
            else -> "image/jpeg"
        }, type)
        val community = inputData.getString(Downloads.COMMUNITY)
        val hasOwnFolder = community != null && settings.getBoolean(SharedPreferencesUtils.SEPARATE_FOLDER_FOR_EACH_SUBREDDIT, false)
        val folder = Downloads.getFolder(settings, MediaKind.of(name.mimeType, null), isNsfw)
        val saved: Uri? = input.use {
            DownloadTarget(applicationContext, folder, if (hasOwnFolder) community else null).save(name) { output -> copy(it, output, size) }
        }
        notification.showSuccess(name, saved)
    }

    private fun copy(input: InputStream, output: OutputStream, size: Long) {
        val buffer = ByteArray(64 * 1024)
        var copied = 0L
        // Most files are there before the user could read about it.
        var lastTold = SystemClock.elapsedRealtime()
        while (true) {
            val count = input.read(buffer)
            if (isStopped) {
                throw IOException("Stopped")
            } else if (count < 0) {
                break
            }
            try {
                output.write(buffer, 0, count)
            } catch (e: IOException) {
                throw DownloadTarget.WriteException(e)
            }
            copied += count
            val now = SystemClock.elapsedRealtime()
            if (now - lastTold > NOTIFICATION_INTERVAL_MILLIS) {
                lastTold = now
                notification.showProgress(this, copied, size)
            }
        }
        if (size in 0 until Long.MAX_VALUE && copied < size) {
            throw IOException("The end is missing")
        }
    }
}
