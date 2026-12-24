package eu.toldi.infinityforlemmy.composer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.annotation.StringRes
import androidx.annotation.WorkerThread
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.UploadedMediaAPI
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.LoadFailure
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import okio.buffer
import okio.source
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Retrofit
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * A picture or video that an instance keeps now.
 *
 * @property isReduced whether the instance only took a smaller version of the picture
 * @property removal the request that deletes it there
 */
class UploadedMedia(val address: String, val isReduced: Boolean, val removal: Call<String>)

/** Sends one picture or video of this device to the instance of an account. */
class MediaUpload(context: Context, private val retrofit: Retrofit, private val token: String) {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver

    @Volatile
    private var call: Call<String>? = null

    @Volatile
    var isCancelled = false
        private set

    private class Failure(@StringRes private val text: Int, status: Int = 0, cause: Throwable? = null) : LoadFailure(status, null, cause) {
        override fun describe(context: Context): String = context.getString(text)
    }

    /** @param onProgress is told how much of the file has left this device, from 0 to 100, if that can be told */
    @WorkerThread
    @JvmOverloads
    @Throws(LoadFailure::class)
    fun send(file: Uri, isVideoAllowed: Boolean = false, onProgress: (Int) -> Unit = {}): UploadedMedia {
        val type = typeOf(file)
        val isPicture = type.startsWith("image/")
        if (!isPicture && !(isVideoAllowed && type.startsWith("video/"))) {
            throw Failure(if (isVideoAllowed) R.string.upload_choose_media else R.string.upload_choose_picture)
        }
        // Lemmy does not know every format that a camera writes.
        if (!isPicture || type in KNOWN_PICTURES) {
            try {
                return send(fileBody(file, type.toMediaType()), type, false, onProgress)
            } catch (failure: TooLarge) {
                if (!isPicture || type == "image/gif") {
                    throw failure
                }
            }
        }
        for (side in if (type in KNOWN_PICTURES) SMALLER_SIDES else listOf(FULL_SIDE) + SMALLER_SIDES) {
            val (picture, newType) = convert(file, side)
            try {
                return send(picture.toRequestBody(newType.toMediaType()), newType, side != FULL_SIDE, onProgress)
            } catch (_: TooLarge) {
                // The next one is smaller.
            }
        }
        throw TooLarge()
    }

    /** Stops it, which makes [send] fail. */
    fun cancel() {
        isCancelled = true
        call?.cancel()
    }

    private class TooLarge : LoadFailure(413, null) {
        override fun describe(context: Context): String = context.getString(R.string.upload_too_large)
    }

    private fun send(file: RequestBody, type: String, isReduced: Boolean, onProgress: (Int) -> Unit): UploadedMedia {
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(type)
        val part = MultipartBody.Part.createFormData("images[]", "attachment" + (extension?.let { ".$it" } ?: ""), Watched(file, onProgress))
        val request = patient(retrofit).create(LemmyAPI::class.java).uploadMedia("Bearer $token", part)
        call = request
        if (isCancelled) {
            request.cancel()
        }
        val response = try {
            request.execute()
        } catch (e: FileNotFoundException) {
            throw Failure(R.string.upload_unreadable, cause = null)
        } catch (e: IOException) {
            throw LoadFailure(0, null, e)
        }
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            // The storage behind Lemmy gives its reason as "msg".
            val reason = response.errorBody()?.use { it.string() }.orEmpty()
            throw if (response.code() == 413 || TOO_LARGE.containsMatchIn(reason)) TooLarge()
            else LoadFailure(response.code(), runCatching { JSONObject(reason).run { optString("error").ifEmpty { optString("msg") } } }
                .getOrNull()?.ifEmpty { null })
        }
        try {
            val answer = JSONObject(body).getJSONArray("files").getJSONObject(0)
            val name = answer.getString("file")
            val address = retrofit.baseUrl().newBuilder("/pictrs/image/")!!.addPathSegment(name).build()
            return UploadedMedia(address.toString(), isReduced,
                retrofit.create(UploadedMediaAPI::class.java).delete(answer.optString("delete_token"), name))
        } catch (e: org.json.JSONException) {
            throw LoadFailure(response.code(), null, e)
        }
    }

    /** An instance may take a while to look through a file before it answers. */
    private fun patient(retrofit: Retrofit): Retrofit {
        val client = retrofit.callFactory() as? OkHttpClient ?: return retrofit
        return retrofit.newBuilder().client(client.newBuilder().writeTimeout(1, TimeUnit.MINUTES)
            .readTimeout(5, TimeUnit.MINUTES).build()).build()
    }

    /** What a picture says about itself counts more than what the app says that it comes from. */
    private fun typeOf(file: Uri): String {
        val header = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { resolver.openInputStream(file)?.use { BitmapFactory.decodeStream(it, null, header) } }
        val extension = MimeTypeMap.getFileExtensionFromUrl(file.toString())
        return (header.outMimeType ?: resolver.getType(file) ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension))
            .orEmpty().lowercase()
    }

    private fun fileBody(file: Uri, type: MediaType): RequestBody {
        try {
            resolver.openInputStream(file)?.close() ?: throw FileNotFoundException()
        } catch (e: Exception) {
            // Also a SecurityException, once the app that shared the file has taken the permission back.
            throw Failure(R.string.upload_unreadable)
        }
        val length = runCatching {
            resolver.query(file, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
            }
        }.getOrNull()
        return object : RequestBody() {
            override fun contentType() = type

            override fun contentLength() = length?.takeIf { it > 0 } ?: -1

            override fun writeTo(sink: BufferedSink) {
                val stream = resolver.openInputStream(file) ?: throw FileNotFoundException()
                stream.source().use(sink::writeAll)
            }
        }
    }

    /** The picture in a format that every instance takes, turned upright, with no side longer than [side]. */
    @Suppress("DEPRECATION")
    private fun convert(file: Uri, side: Int): Pair<ByteArray, String> {
        val picture = try {
            Glide.with(context).asBitmap().load(file).diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                .centerInside().submit(side, side).get()
        } catch (e: Exception) {
            throw Failure(R.string.upload_unreadable)
        }
        val bytes = ByteArrayOutputStream()
        // Only one of them can be transparent.
        val (format, type) = if (picture.hasAlpha()) Bitmap.CompressFormat.WEBP to "image/webp" else Bitmap.CompressFormat.JPEG to "image/jpeg"
        picture.compress(format, 85, bytes)
        return bytes.toByteArray() to type
    }

    /** Tells how much of the body has been written. */
    private class Watched(private val body: RequestBody, private val onProgress: (Int) -> Unit) : RequestBody() {
        override fun contentType() = body.contentType()

        override fun contentLength() = body.contentLength()

        override fun writeTo(sink: BufferedSink) {
            val length = contentLength()
            if (length <= 0) {
                body.writeTo(sink)
                return
            }
            var written = 0L
            var last = -1
            val watched = object : ForwardingSink(sink) {
                override fun write(source: Buffer, byteCount: Long) {
                    super.write(source, byteCount)
                    written += byteCount
                    val percent = (written * 100 / length).toInt().coerceAtMost(100)
                    if (percent != last) {
                        last = percent
                        onProgress(percent)
                    }
                }
            }.buffer()
            body.writeTo(watched)
            watched.flush()
        }
    }

    companion object {
        private val KNOWN_PICTURES = setOf("image/apng", "image/avif", "image/gif", "image/jpeg", "image/jpg", "image/jxl", "image/png", "image/webp")
        private const val FULL_SIDE = 4096
        private val SMALLER_SIDES = listOf(2048, 1200)
        private val TOO_LARGE = Regex("too (large|wide|tall|many pixels)", RegexOption.IGNORE_CASE)
    }
}
