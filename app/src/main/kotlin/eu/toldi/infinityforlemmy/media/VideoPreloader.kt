package eu.toldi.infinityforlemmy.media

import android.net.Uri
import android.util.LruCache
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.MetadataRetriever
import com.google.android.exoplayer2.extractor.ExtractorsFactory
import com.google.android.exoplayer2.source.ProgressiveMediaSource
import com.google.android.exoplayer2.source.TrackGroupArray
import com.google.android.exoplayer2.upstream.DataSpec
import com.google.android.exoplayer2.upstream.DefaultLoadErrorHandlingPolicy
import com.google.android.exoplayer2.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import com.google.android.exoplayer2.upstream.cache.CacheDataSource
import com.google.android.exoplayer2.upstream.cache.CacheWriter
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Loads what the player needs to start with a video, before anybody gets to it. It takes one video after the other.
 *
 * @param createSource has the parameters of [VideoFiles.open]
 */
class VideoPreloader internal constructor(
    private val extractors: ExtractorsFactory, private val createSource: (reach: Long, isWanted: () -> Boolean) -> CacheDataSource.Factory,
) {
    /** @property link that of the post, by which the shape is remembered */
    data class Video(val address: String, val link: String)

    private companion object {
        /** Enough for some seconds, in bytes. */
        const val BEGINNING = 3L shl 20
        const val SECONDS_UNTIL_THREAD_ENDS = 30L
    }

    private val thread = ThreadPoolExecutor(1, 1, SECONDS_UNTIL_THREAD_ENDS, TimeUnit.SECONDS, LinkedBlockingQueue())
        .apply { allowCoreThreadTimeOut(true) }
    /** By their addresses. What does not work is not tried again either, because the player has to tell the user. */
    private val finished = LruCache<String, Boolean>(200)
    private var jobs = emptyList<Job>()

    /**
     * Goes on with these, and with nothing else.
     *
     * @param reach how far into a file to go that only comes as a whole, in bytes
     */
    fun load(videos: List<Video>, reach: Long) {
        val wanted = videos.filter { finished[it.address] == null }
        val (kept, others) = jobs.partition { it.video in wanted }
        others.forEach(Job::stop)
        jobs = kept + (wanted - kept.map(Job::video).toSet()).map { Job(it, reach) }
    }

    fun stop() = load(emptyList(), 0)

    private inner class Job(val video: Video, private val reach: Long) {
        @Volatile
        private var isWanted = true
        private val task: Future<*> = thread.submit(Runnable { work() })

        fun stop() {
            isWanted = false
            task.cancel(true)
        }

        private fun work() {
            val source = createSource(reach) { isWanted }
            val file = Uri.parse(video.address)
            try {
                CacheWriter(source.createDataSource(), DataSpec(file, 0, BEGINNING), null, null).cache()
                // Where in the file everything is may only be written at its end, which the player looks for first.
                val media = ProgressiveMediaSource.Factory(source, extractors).setLoadErrorHandlingPolicy(OneAttempt)
                rememberShape(MetadataRetriever.retrieveMetadata(media, MediaItem.fromUri(file)).get())
            } catch (e: IOException) {
                // The player will find out, too.
            } catch (e: ExecutionException) {
            } catch (e: InterruptedException) {
            }
            if (isWanted) {
                finished.put(video.address, true)
            }
        }

        private fun rememberShape(tracks: TrackGroupArray) {
            for (i in 0 until tracks.length) {
                val format = tracks[i].getFormat(0)
                if (format.width > 0 && format.height > 0) {
                    val shape = format.width * format.pixelWidthHeightRatio / format.height
                    VideoMemory.shapes.put(video.link, if (format.rotationDegrees % 180 == 0) shape else 1 / shape)
                }
            }
        }
    }

    private object OneAttempt : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(error: LoadErrorInfo) = C.TIME_UNSET
    }
}
