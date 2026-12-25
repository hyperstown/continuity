package eu.toldi.infinityforlemmy.media

import android.app.Application
import android.content.SharedPreferences
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.Tracks
import com.google.android.exoplayer2.audio.AudioAttributes
import com.google.android.exoplayer2.source.ProgressiveMediaSource
import com.google.android.exoplayer2.upstream.DataSource
import com.google.android.exoplayer2.video.VideoSize
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import javax.inject.Inject
import javax.inject.Named

/** The video on one page of the viewer. It goes on while the screen turns. */
class VideoModel(application: Application, state: SavedStateHandle) : AndroidViewModel(application), Player.Listener {
    private companion object {
        const val PLACE = "place"
        const val POSITION = "position"
        const val SPEED = "speed"
        const val IS_MUTED = "is_muted"
        const val IS_PAUSED = "is_paused"
        val MOVIE: AudioAttributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
    }

    @Inject
    @field:Named("default")
    lateinit var settings: SharedPreferences

    @Inject
    @field:Named("video")
    lateinit var source: DataSource.Factory

    val player: ExoPlayer = ExoPlayer.Builder(application).setHandleAudioBecomingNoisy(true).build()
    /** The width divided by the height, as soon as that is known. */
    val shape = MutableLiveData<Float>()
    val isPlaying = MutableLiveData(false)
    val isLoading = MutableLiveData(true)
    val hasFailed = MutableLiveData(false)
    /** Null for a video without sound. */
    val isMuted = MutableLiveData<Boolean?>()

    /** In percent. */
    var speed = 100
        set(value) {
            field = value
            player.setPlaybackSpeed(value / 100f)
        }

    /** Where Android had to end the app, or where the user has left the page. */
    private val place: Bundle? = state[PLACE]
    private var address: String? = null
    private var wantsSound = true

    init {
        (application as Infinity).appComponent.inject(this)
        player.addListener(this)
        player.playWhenReady = place?.getBoolean(IS_PAUSED) != true
        player.repeatMode = if (settings.getBoolean(SharedPreferencesUtils.LOOP_VIDEO, true)) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        speed = place?.getInt(SPEED) ?: settings.getString(SharedPreferencesUtils.DEFAULT_PLAYBACK_SPEED, "100")!!.toInt()
        state.setSavedStateProvider(PLACE) {
            bundleOf(POSITION to player.currentPosition, SPEED to speed, IS_MUTED to !wantsSound, IS_PAUSED to !player.playWhenReady)
        }
    }

    /**
     * Has to be called before the video can start, and again if its address changes.
     *
     * @param position where to start, in milliseconds
     */
    fun open(address: String, isNsfw: Boolean, position: Long) {
        if (address == this.address && hasFailed.value != true) {
            return
        }
        val isNew = this.address == null
        this.address = address
        val start = if (isNew) place?.getLong(POSITION) ?: position else player.currentPosition
        if (isNew) {
            val isMuted = place?.getBoolean(IS_MUTED) ?: (settings.getBoolean(SharedPreferencesUtils.MUTE_VIDEO, false)
                    || isNsfw && settings.getBoolean(SharedPreferencesUtils.MUTE_NSFW_VIDEO, false))
            wantsSound = !isMuted
            player.volume = if (isMuted) 0f else 1f
        }
        player.setMediaSource(ProgressiveMediaSource.Factory(source).createMediaSource(MediaItem.fromUri(address)), start)
        if (hasFailed.value == true) {
            start()
        }
    }

    /** Goes on where it was, unless the user has paused it. */
    fun start() {
        if (player.playbackState == Player.STATE_IDLE) {
            hasFailed.value = false
            isLoading.value = true
            player.prepare()
        }
    }

    /** Also gives back what the device needs to play a video, of which it has not much. */
    fun stop() = player.stop()

    fun toggleSound() {
        wantsSound = !wantsSound
        updateSound()
    }

    private fun updateSound() {
        val hasSound = player.currentTracks.containsType(C.TRACK_TYPE_AUDIO)
        isMuted.value = if (hasSound) !wantsSound else null
        player.volume = if (wantsSound) 1f else 0f
        // Music of other apps goes on as long as nothing can be heard here.
        player.setAudioAttributes(MOVIE, hasSound && wantsSound)
    }

    override fun onTracksChanged(tracks: Tracks) {
        if (!tracks.isEmpty) {
            updateSound()
        }
    }

    override fun onVideoSizeChanged(size: VideoSize) {
        if (size.height > 0) {
            shape.value = size.width * size.pixelWidthHeightRatio / size.height
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        this.isPlaying.value = isPlaying
    }

    override fun onPlaybackStateChanged(state: Int) {
        isLoading.value = state == Player.STATE_BUFFERING
    }

    override fun onPlayerError(error: PlaybackException) {
        hasFailed.value = true
    }

    override fun onCleared() = player.release()
}
