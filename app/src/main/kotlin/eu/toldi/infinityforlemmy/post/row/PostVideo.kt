package eu.toldi.infinityforlemmy.post.row

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.view.isVisible
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.Tracks
import com.google.android.exoplayer2.ui.PlayerView
import com.google.android.exoplayer2.video.VideoSize
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.media.MediaLookup
import eu.toldi.infinityforlemmy.media.VideoMemory
import eu.toldi.infinityforlemmy.post.Post
import retrofit2.Call

/** A video that plays by itself while it is on the screen, whenever [Autoplay] gives it the player. */
internal class PostVideo(private val rows: PostRows, private val autoplay: Autoplay, parent: ViewGroup) : PostMedia, Player.Listener {
    private val settings = rows.settings
    private val frame = VideoFrame(rows, parent)
    private val view: PlayerView = parent.findViewById(R.id.post_video_player)
    private val failure: View = parent.findViewById(R.id.post_video_failure)
    private val soundButton: ImageView = view.findViewById(R.id.mute_exo_playback_control_view)
    /** Stands in for the one above while the controls are hidden. */
    private val cornerSoundButton: ImageView = parent.findViewById(R.id.post_video_sound)

    private var post: Post? = null
    /** Null until it is known. */
    private var address: String? = null
    private var lookup: Call<String>? = null

    /** Null while another video has it. */
    private var player: ExoPlayer? = null
    private var isMuted = true
    private var hasSound = false
    /** By the user, or because the headphones are gone. */
    private var isPaused = false
    private var hasEnded = false
    private var hasFailed = false
    /** Whether it has begun again by itself. */
    private var hasRepeated = false

    init {
        // The last picture stays when the player goes.
        view.setKeepContentOnPlayerReset(true)
        view.findViewById<View>(R.id.fullscreen_exo_playback_control_view).setOnClickListener { openFullScreen() }
        parent.findViewById<View>(R.id.post_video_thumbnail).setOnClickListener { openFullScreen() }
        soundButton.setOnClickListener { toggleSound() }
        cornerSoundButton.setOnClickListener { toggleSound() }
        view.findViewById<View>(R.id.exo_pause).setOnClickListener {
            isPaused = true
            player?.pause()
        }
        view.findViewById<View>(R.id.exo_play).setOnClickListener { startByHand() }
        if (settings.easierFullScreen) {
            view.setOnClickListener {
                // The controls appear before the tap is reported.
                view.hideController()
                openFullScreen()
            }
            view.setOnLongClickListener {
                view.showController()
                true
            }
            view.setControllerVisibilityListener { showSound() }
        } else {
            // A tap shows and hides the controls, but only where the player is.
            view.setOnClickListener {
                if (player == null) {
                    startByHand()
                }
            }
        }
        failure.setOnClickListener { post?.let(::lookUp) }
    }

    override fun bind(post: Post) {
        if (this.post?.id != post.id || this.post?.url != post.url) {
            autoplay.takePlayerFrom(this)
            startOver()
            address = null
            failure.isVisible = false
            isMuted = settings.muteAutoplay || post.isNSFW && settings.muteNsfw
            frame.bind(post)
        } else if (post.videoUrl == null) {
            // It was loaded again.
            post.videoUrl = address
        }
        this.post = post
        address = post.videoUrl
        if (address == null && lookup == null && !failure.isVisible) {
            lookUp(post)
        }
    }

    private fun lookUp(post: Post) {
        failure.isVisible = false
        lookup = rows.videos.start(post, object : ApiCall.Listener<MediaLookup.Found> {
            override fun onSuccess(result: MediaLookup.Found) {
                val shown = this@PostVideo.post
                if (shown != null && shown.id == post.id) {
                    lookup = null
                    address = post.videoUrl
                    shown.videoUrl = address
                    autoplay.chooseSoon()
                }
            }

            override fun onFailure(reason: LoadFailure) {
                if (this@PostVideo.post?.id == post.id) {
                    lookup = null
                    failure.isVisible = true
                }
            }
        })
    }

    override fun recycle() {
        lookup?.cancel()
        lookup = null
        post = null
        address = null
        frame.recycle()
    }

    /** Where it was the last time, in milliseconds. */
    private fun getPlace() = address?.let(VideoMemory.places::get) ?: 0

    private fun openFullScreen() {
        val post = post ?: return
        rows.openVideo(post, player?.currentPosition ?: getPlace())
    }

    private fun startByHand() {
        startOver()
        if (address != null) {
            autoplay.play(this)
        }
    }

    // For the list

    /** Whether enough of it can be seen, and it has not come to its end. */
    fun wantsToPlay(): Boolean {
        val visible = Rect()
        val area = view.width * view.height
        return address != null && !hasEnded && !hasFailed && area > 0 && view.getGlobalVisibleRect(visible)
                && visible.width() * visible.height() >= settings.autoplayVisibleArea * area
    }

    /** @param player the list's player, or null if another video gets it */
    fun setPlayer(player: ExoPlayer?) {
        if (this.player?.playbackState != Player.STATE_IDLE) {
            // Otherwise that has been done, and the viewer may have gone on since.
            rememberPlace()
        }
        this.player?.removeListener(this)
        this.player = player
        view.player = player
        view.keepScreenOn = false
        hasSound = false
        showSound()
        if (player != null) {
            if (settings.rememberMuting) {
                VideoMemory.isMuted?.let { isMuted = it }
            }
            player.addListener(this)
            autoplay.players.setMuted(player, isMuted)
            autoplay.players.open(player, address!!, 0)
        }
    }

    /** Begins or goes on where it was, unless it was paused. */
    fun play() {
        val player = player ?: return
        if (player.playbackState == Player.STATE_IDLE) {
            // The viewer may have gone on with it in the meantime.
            player.seekTo(getPlace())
            player.prepare()
        } else if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0)
        }
        player.playWhenReady = !isPaused
    }

    /** Forgets why it does not play. */
    fun startOver() {
        isPaused = false
        hasEnded = false
        hasFailed = false
        hasRepeated = false
    }

    fun tryAgain() {
        hasFailed = false
    }

    private fun rememberPlace() {
        val player = player ?: return
        val address = address ?: return
        if (hasEnded) {
            VideoMemory.places.remove(address)
        } else {
            VideoMemory.places.put(address, player.currentPosition)
        }
    }

    // The sound

    private fun toggleSound() {
        val player = player ?: return
        isMuted = !isMuted
        if (settings.rememberMuting) {
            VideoMemory.isMuted = isMuted
        }
        autoplay.players.setMuted(player, isMuted)
        showSound()
    }

    private fun showSound() {
        listOf(soundButton, cornerSoundButton).forEach {
            it.setImageResource(if (isMuted) R.drawable.ic_mute_24dp else R.drawable.ic_unmute_24dp)
            it.contentDescription = rows.activity.getString(if (isMuted) R.string.unmute else R.string.mute)
        }
        soundButton.isVisible = hasSound
        cornerSoundButton.isVisible = hasSound && settings.easierFullScreen && !view.isControllerVisible
    }

    // What the player reports

    override fun onTracksChanged(tracks: Tracks) {
        val player = player
        if (player != null && !tracks.isEmpty) {
            hasSound = autoplay.players.setMuted(player, isMuted)
            showSound()
        }
    }

    override fun onVideoSizeChanged(size: VideoSize) {
        // It is empty when the player lets go of the video.
        if (size.width > 0 && size.height > 0) {
            frame.setShape(size.width * size.pixelWidthHeightRatio / size.height)
        }
    }

    override fun onRenderedFirstFrame() = frame.uncover()

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        // Once the user has seen all of it, the screen may turn off.
        view.keepScreenOn = isPlaying && !hasRepeated
        if (!isPlaying) {
            rememberPlace()
        }
    }

    override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
            hasRepeated = true
            view.keepScreenOn = false
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
            isPaused = true
        }
    }

    override fun onPlaybackStateChanged(state: Int) {
        if (state == Player.STATE_ENDED) {
            hasEnded = true
            autoplay.chooseSoon()
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        hasFailed = true
        autoplay.chooseSoon()
    }
}

internal class PostVideoRow(rows: PostRows, view: ViewGroup, layout: Int, val video: PostVideo) : PostRow(rows, view, layout, video)
