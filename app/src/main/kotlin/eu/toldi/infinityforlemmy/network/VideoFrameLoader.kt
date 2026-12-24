package eu.toldi.infinityforlemmy.network

import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.os.Build
import com.bumptech.glide.Priority
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.data.DataFetcher
import com.bumptech.glide.load.model.ModelLoader
import com.bumptech.glide.load.model.ModelLoaderFactory
import com.bumptech.glide.load.model.MultiModelLoaderFactory
import com.bumptech.glide.request.target.Target
import com.bumptech.glide.signature.ObjectKey
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Asks Glide for the first picture of a video. Lemmy only has thumbnails for few videos. */
data class VideoFrame(val address: String)

/** Loads just as much of a video as is needed for its first picture. */
class VideoFrameLoader(private val client: OkHttpClient) : ModelLoader<VideoFrame, Bitmap> {
    class Factory(private val client: OkHttpClient) : ModelLoaderFactory<VideoFrame, Bitmap> {
        override fun build(factory: MultiModelLoaderFactory) = VideoFrameLoader(client)

        override fun teardown() {}
    }

    override fun handles(model: VideoFrame) = true

    override fun buildLoadData(model: VideoFrame, width: Int, height: Int, options: Options) =
        ModelLoader.LoadData(ObjectKey(model), Fetcher(client, model.address, width))

    private class Fetcher(client: OkHttpClient, address: String, private val width: Int) : DataFetcher<Bitmap> {
        private val source = RemoteFile(client, address)

        override fun loadData(priority: Priority, callback: DataFetcher.DataCallback<in Bitmap>) {
            val frame = try {
                readFrame()
            } catch (e: Exception) {
                callback.onLoadFailed(e)
                return
            }
            if (frame == null) callback.onLoadFailed(IOException("No picture in the video")) else callback.onDataReady(frame)
        }

        private fun readFrame(): Bitmap? {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(source)
                val videoWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val videoHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val isLarger = width != Target.SIZE_ORIGINAL && width < minOf(videoWidth, videoHeight)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && isLarger) {
                    // Both sides of the picture, which may still be turned, get at least as long as they have to be.
                    val longer = (width.toLong() * maxOf(videoWidth, videoHeight) / minOf(videoWidth, videoHeight)).toInt()
                    return retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, longer, longer)
                }
                return retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                retriever.release()
            }
        }

        override fun cleanup() = source.close()

        override fun cancel() = source.cancel()

        override fun getDataClass() = Bitmap::class.java

        // Glide keeps the finished picture then, instead of what this has loaded.
        override fun getDataSource() = DataSource.LOCAL
    }
}

/** A file on a server, of which only the parts are loaded that are read. */
internal class RemoteFile(private val client: OkHttpClient, private val address: String) : MediaDataSource() {
    private companion object {
        const val PART = 256 * 1024
        /** A video whose beginning is larger than this is not worth it. */
        const val MOST_PARTS = 24
    }

    private val parts = HashMap<Long, ByteArray>()
    private var size = -1L

    @Volatile
    private var call: Call? = null

    @Volatile
    private var isCancelled = false

    @Synchronized
    override fun getSize(): Long {
        if (size < 0) {
            load(0)
        }
        return size
    }

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, count: Int): Int {
        if (count == 0) {
            return 0
        }
        val number = position / PART
        val part = parts[number] ?: load(number)
        val start = (position % PART).toInt()
        if (start >= part.size) {
            return -1
        }
        val read = minOf(count, part.size - start)
        part.copyInto(buffer, offset, start, start + read)
        return read
    }

    private fun load(number: Long): ByteArray {
        if (isCancelled) {
            throw IOException("Cancelled")
        }
        if (parts.size >= MOST_PARTS) {
            throw IOException("Too much to load")
        }
        val start = number * PART
        if (size in 0..start) {
            return ByteArray(0)
        }
        val request = Request.Builder().url(address).header("Range", "bytes=$start-${start + PART - 1}").build()
        val part = client.newCall(request).also { call = it }.execute().use { response ->
            if (response.code != 206) {
                // The server only gives the whole file.
                throw IOException("Unexpected answer ${response.code}")
            }
            size = response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                ?: throw IOException("The size is not known")
            response.body!!.bytes()
        }
        parts[number] = part
        return part
    }

    fun cancel() {
        isCancelled = true
        call?.cancel()
    }

    override fun close() = parts.clear()
}
