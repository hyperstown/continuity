package eu.toldi.infinityforlemmy.media

import android.content.Context
import android.content.SharedPreferences
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.audio.AudioAttributes
import com.google.android.exoplayer2.source.ProgressiveMediaSource
import com.google.android.exoplayer2.upstream.DataSource
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils

/** What the players in lists and in the viewer have in common. */
class VideoPlayers(private val context: Context, private val source: DataSource.Factory, private val settings: SharedPreferences) {
    private companion object {
        val MOVIE: AudioAttributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
    }

    /** Whoever asks for a player has to release it. */
    fun create(): ExoPlayer = ExoPlayer.Builder(context).setHandleAudioBecomingNoisy(true).build()

    /**
     * Puts a video into a player, which still has to load it.
     *
     * @param position where to start, in milliseconds
     */
    fun open(player: ExoPlayer, address: String, position: Long) {
        player.repeatMode = if (settings.getBoolean(SharedPreferencesUtils.LOOP_VIDEO, true)) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        player.setMediaSource(ProgressiveMediaSource.Factory(source).createMediaSource(MediaItem.fromUri(address)), position)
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
