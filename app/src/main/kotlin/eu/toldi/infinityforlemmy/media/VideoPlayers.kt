package eu.toldi.infinityforlemmy.media

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.DefaultLoadControl
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.audio.AudioAttributes
import com.google.android.exoplayer2.source.ProgressiveMediaSource
import com.google.android.exoplayer2.upstream.DataSource
import com.google.android.exoplayer2.upstream.DataSpec
import com.google.android.exoplayer2.upstream.cache.Cache
import com.google.android.exoplayer2.upstream.cache.CacheDataSource
import com.google.android.exoplayer2.upstream.cache.CacheWriter
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import okhttp3.Call
import java.io.File

/**
 * What the players in lists and in the viewer have in common.
 *
 * @param cache where they find what they have played before
 * @param folder for files that are being loaded, and for nothing else
 */
class VideoPlayers(
    private val context: Context, client: Call.Factory, private val cache: Cache, folder: File, private val settings: SharedPreferences,
) {
    private companion object {
        val MOVIE: AudioAttributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()

        // How much of a video has to be there, in milliseconds
        const val TO_START = 1_000
        const val TO_GO_ON = 2_500
        const val IN_VIEWER = 50_000
        const val LEAST_IN_LIST = 10_000
        const val MOST_IN_LIST = 20_000
    }

    private val files = VideoFiles(client, folder, ::keep)
    private val extractors = WebmExtractor.Factory(files)
    private val source = cached { VideoSource(files) }
    val preloader = VideoPreloader(extractors) { reach, isWanted -> cached { VideoSource(files, reach, isWanted) } }

    private fun cached(source: DataSource.Factory) = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(source)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private fun keep(address: String) {
        CacheWriter(source.createDataSource(), DataSpec(Uri.parse(address)), null, null).cache()
    }

    /**
     * Whoever asks for a player has to release it.
     *
     * @param isInList Many of the videos there are scrolled past, so it does not load as much of them.
     */
    fun create(isInList: Boolean): ExoPlayer {
        val loading = DefaultLoadControl.Builder()
        if (isInList) {
            loading.setBufferDurationsMs(LEAST_IN_LIST, MOST_IN_LIST, TO_START, TO_GO_ON)
        } else {
            loading.setBufferDurationsMs(IN_VIEWER, IN_VIEWER, TO_START, TO_GO_ON)
        }
        return ExoPlayer.Builder(context).setLoadControl(loading.build()).setHandleAudioBecomingNoisy(true).build()
    }

    /**
     * Puts a video into a player, which still has to load it.
     *
     * @param position where to start, in milliseconds
     */
    fun open(player: ExoPlayer, address: String, position: Long) {
        player.repeatMode = if (settings.getBoolean(SharedPreferencesUtils.LOOP_VIDEO, true)) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        player.setMediaSource(ProgressiveMediaSource.Factory(source, extractors).createMediaSource(MediaItem.fromUri(address)), position)
    }

    /** @return whether the video has sound at all, as far as that is known */
    fun setMuted(player: ExoPlayer, isMuted: Boolean): Boolean {
        val hasSound = player.currentTracks.containsType(C.TRACK_TYPE_AUDIO)
        player.volume = if (isMuted) 0f else 1f
        // Music of other apps goes on as long as nothing can be heard here.
        player.setAudioAttributes(MOVIE, hasSound && !isMuted)
        return hasSound
    }
}
