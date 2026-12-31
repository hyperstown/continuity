package eu.toldi.infinityforlemmy.media

import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.upstream.DataSourceException
import com.google.common.util.concurrent.SettableFuture
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.ExecutionException

/**
 * Gets parts of videos from their servers. Some servers only give whole files, and Lemmy's are among them. Such a file is loaded once, for
 * everyone who needs a part of it.
 *
 * @param folder only for this. What is in it at first is left over from the last time.
 * @param keep what to do with a file that was loaded as a whole. By its address, it can still be read from here then.
 */
internal class VideoFiles(
    private val client: Call.Factory,
    private val folder: File,
    private val keep: (address: String) -> Unit,
    private val limits: SharedDownload.Limits = SharedDownload.Limits(),
) {
    /** @property length in bytes, or null if nobody knows */
    class Part(val content: InputStream, val length: Long?)

    /** By their addresses. The others are guarded by it, too. */
    private val downloads = HashMap<String, SharedDownload>()
    /** The addresses of files that the device has no room for. */
    private val tooLarge = HashSet<String>()
    /** The addresses of files of which the servers have sent a part. */
    private val inParts = HashSet<String>()
    private var isFolderClean = false

    /** @return whether its server has sent a part of it. If not, it only sends all of it, or nobody has asked it yet. */
    fun comesInParts(address: String) = synchronized(downloads) { address in inParts }

    /**
     * @param length in bytes, or null for everything that follows
     * @param reach how far into a file to go that only comes as a whole, in bytes
     * @param isWanted is asked now and then while somebody waits for the part. If not, they get an exception.
     */
    @Throws(IOException::class)
    fun open(address: String, position: Long, length: Long?, reach: Long, isWanted: () -> Boolean): Part =
        Opening(address, position, length, reach, isWanted).run()

    private inner class Opening(
        private val address: String, private val position: Long, private val length: Long?, private val reach: Long,
        private val isWanted: () -> Boolean,
    ) {
        fun run(): Part {
            synchronized(downloads) { join() }?.let { return it }
            val url = address.toHttpUrlOrNull() ?: throw IOException("Not the address of a file")
            val end = if (length == null) "" else (position + length - 1).toString()
            val request = Request.Builder().url(url).header("Range", "bytes=$position-$end")
                // Nobody could tell where in the file something is otherwise.
                .header("Accept-Encoding", "identity").build()
            val answer = client.newCall(request).await()
            try {
                return read(answer)
            } catch (e: IOException) {
                answer.close()
                throw e
            }
        }

        private fun join(): Part? {
            val download = downloads[address] ?: return null
            checkPosition(download.size)
            return download.open(position, isWanted)?.let { Part(it, getLength(download.size)) }
        }

        /** For a file that has to be loaded as a whole */
        private fun checkPosition(size: Long?) {
            if (size != null && position > size) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            if (position > reach) {
                throw IOException("Too far into the file")
            }
        }

        private fun getLength(size: Long?) = length ?: size?.minus(position)

        private fun read(answer: Response): Part {
            val body = answer.body!!
            val size = body.contentLength().takeIf { it >= 0 }
            if (answer.code == 416) {
                val whole = answer.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                answer.close()
                // The part begins where the file ends.
                return if (whole == position) Part(ByteArray(0).inputStream(), 0)
                    else throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            if (!answer.isSuccessful) {
                throw IOException("The server answered ${answer.code}")
            }
            if (answer.code == 206) {
                synchronized(downloads) { inParts.add(address) }
                return Part(body.byteStream(), length ?: size)
            }
            // This is the whole file. The server may give parts of it nevertheless, but some that say so do not.
            val hasParts = size != null && answer.header("Accept-Ranges") == "bytes"
            if (position == 0L && hasParts) {
                return Part(body.byteStream(), getLength(size))
            }
            checkPosition(size)
            share(answer, size)?.let { return it }
            body.source().skip(position)
            return Part(body.byteStream(), getLength(size))
        }

        /** @return null if the device has no room for it */
        private fun share(answer: Response, size: Long?): Part? = synchronized(downloads) {
            join()?.let {
                // Somebody else was faster.
                answer.close()
                return it
            }
            if (address in tooLarge || size != null && size > limits.largest) {
                return null
            }
            val copy = createCopy() ?: return null
            val download = SharedDownload(answer.body!!.byteStream(), size, copy, limits, { keep(address) }, { end(address, it) })
            downloads[address] = download
            val part = join()
            if (part == null) end(address, download) else download.start()
            part
        }
    }

    private fun createCopy(): File? {
        if (!isFolderClean) {
            folder.deleteRecursively()
            isFolderClean = true
        }
        folder.mkdirs()
        return try {
            File.createTempFile("video", null, folder)
        } catch (e: IOException) {
            null
        }
    }

    private fun end(address: String, download: SharedDownload) {
        synchronized(downloads) {
            // There may be a new one for the same file already.
            if (downloads[address] === download) {
                downloads.remove(address)
            }
            if (download.isTooLarge) {
                tooLarge.add(address)
            }
        }
    }

    /** Unlike OkHttp's own way of waiting, this ends as soon as its thread is interrupted, which is how players stop. */
    private fun Call.await(): Response {
        val answer = SettableFuture.create<Response>()
        enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                if (!answer.set(response)) {
                    response.close()
                }
            }

            override fun onFailure(call: Call, e: IOException) {
                answer.setException(e)
            }
        })
        try {
            return answer.get()
        } catch (e: InterruptedException) {
            answer.cancel(false)
            cancel()
            throw InterruptedIOException()
        } catch (e: ExecutionException) {
            throw IOException(e.cause)
        }
    }
}
