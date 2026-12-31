package eu.toldi.infinityforlemmy.media

import android.net.Uri
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.upstream.BaseDataSource
import com.google.android.exoplayer2.upstream.DataSpec
import com.google.android.exoplayer2.upstream.HttpDataSource.HttpDataSourceException
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException

/** Hands the players what [VideoFiles] gets, which has the same parameters. */
internal class VideoSource(private val files: VideoFiles, private val reach: Long = Long.MAX_VALUE, private val isWanted: () -> Boolean = { true }) :
    BaseDataSource(/* isNetwork = */ true) {
    private companion object {
        const val UNKNOWN = C.LENGTH_UNSET.toLong()
    }

    private var spec: DataSpec? = null
    private var content: InputStream? = null
    /** In bytes, or [UNKNOWN]. */
    private var left = 0L

    override fun open(spec: DataSpec): Long {
        this.spec = spec
        transferInitializing(spec)
        val part = try {
            files.open(spec.uri.toString(), spec.position, spec.length.takeIf { it != UNKNOWN }, reach, isWanted)
        } catch (e: IOException) {
            throw HttpDataSourceException.createForIOException(e, spec, HttpDataSourceException.TYPE_OPEN)
        }
        content = part.content
        left = part.length ?: UNKNOWN
        transferStarted(spec)
        return left
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) {
            return 0
        }
        if (left == 0L) {
            return C.RESULT_END_OF_INPUT
        }
        val count = try {
            if (!isWanted()) {
                throw InterruptedIOException()
            }
            content!!.read(buffer, offset, if (left == UNKNOWN) length else minOf(left, length.toLong()).toInt())
        } catch (e: IOException) {
            throw HttpDataSourceException.createForIOException(e, spec!!, HttpDataSourceException.TYPE_READ)
        }
        if (count < 0) {
            return C.RESULT_END_OF_INPUT
        }
        if (left != UNKNOWN) {
            left -= count
        }
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = if (content == null) null else spec?.uri

    override fun close() {
        val content = content ?: return
        this.content = null
        try {
            content.close()
        } catch (e: IOException) {
            throw HttpDataSourceException.createForIOException(e, spec!!, HttpDataSourceException.TYPE_CLOSE)
        } finally {
            transferEnded()
        }
    }
}
