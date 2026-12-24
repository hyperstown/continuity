package eu.toldi.infinityforlemmy.post.row

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.Tracks
import com.google.android.exoplayer2.ui.DefaultTimeBar
import com.google.android.exoplayer2.ui.PlayerView
import com.google.android.exoplayer2.ui.TimeBar
import com.google.android.exoplayer2.video.VideoSize
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.VideoLookup
import eu.toldi.infinityforlemmy.videoautoplay.AutoplayVideoFrame
import eu.toldi.infinityforlemmy.videoautoplay.ExoPlayerViewHelper
import eu.toldi.infinityforlemmy.videoautoplay.Playable
import eu.toldi.infinityforlemmy.videoautoplay.ToroPlayer
import eu.toldi.infinityforlemmy.videoautoplay.ToroUtil
import eu.toldi.infinityforlemmy.videoautoplay.VideoMuteState
import eu.toldi.infinityforlemmy.videoautoplay.media.PlaybackInfo
import eu.toldi.infinityforlemmy.videoautoplay.widget.Container
import retrofit2.Call

/** A video that plays by itself while it is on the screen. */
internal class PostVideo(private val rows: PostRows, frame: ViewGroup) : PostMedia, ToroPlayer {
    /** The row that contains it. */
    lateinit var row: PostRow

    private val settings = rows.settings
    private val player: PlayerView = frame.findViewById(R.id.post_video_player)
    private val failure: ImageView = frame.findViewById(R.id.post_video_failure)
    private val muteButton: ImageView = player.findViewById(R.id.mute_exo_playback_control_view)
    private val fullscreenButton: ImageView = player.findViewById(R.id.fullscreen_exo_playback_control_view)
    private val video = AutoplayVideoFrame(frame.findViewById(R.id.post_video_frame), frame.findViewById(R.id.post_video_thumbnail),
        player, muteButton, fullscreenButton, settings.easierFullScreen)

    private var post: Post? = null
    /** Null until it is known. */
    private var address: Uri? = null
    private var lookup: Call<String>? = null

    private var container: Container? = null
    private var helper: ExoPlayerViewHelper? = null
    private var isMuted = true
    private var isPausedByUser = false

    init {
        muteButton.setOnClickListener {
            helper?.let {
                isMuted = it.volume != 0f
                it.volume = if (isMuted) 0f else 1f
                video.showSound(isMuted)
                if (settings.rememberMuting) {
                    VideoMuteState.set(isMuted)
                }
            }
        }
        fullscreenButton.setOnClickListener {
            post?.let { rows.openVideo(it, helper?.latestPlaybackInfo?.resumePosition ?: 0) }
        }
        player.findViewById<View>(R.id.exo_pause).setOnClickListener {
            pause()
            isPausedByUser = true
            rememberPlace()
        }
        player.findViewById<View>(R.id.exo_play).setOnClickListener {
            isPausedByUser = false
            play()
        }
        player.findViewById<DefaultTimeBar>(R.id.exo_progress).addListener(object : TimeBar.OnScrubListener {
            override fun onScrubStart(timeBar: TimeBar, position: Long) {}

            override fun onScrubMove(timeBar: TimeBar, position: Long) {}

            override fun onScrubStop(timeBar: TimeBar, position: Long, canceled: Boolean) {
                if (!canceled) {
                    rememberPlace()
                }
            }
        })
        failure.setOnClickListener { post?.let(::lookUp) }
    }

    override fun bind(post: Post) {
        val isSame = this.post?.id == post.id && this.post?.url == post.url
        this.post = post
        if (!isSame) {
            address = null
            failure.visibility = View.GONE
            isMuted = (if (settings.rememberMuting) VideoMuteState.get() else null)
                ?: (settings.muteAutoplay || post.isNSFW && settings.muteNsfw)
            video.bind(post, post.previews.firstOrNull(), rows.fixedHeight != null, rows.glide, rows.downsampling)
        }
        if (!VideoLookup.isNeededFor(post)) {
            address = Uri.parse(post.videoUrl)
        } else if (lookup == null && failure.visibility != View.VISIBLE) {
            lookUp(post)
        }
    }

    private fun lookUp(post: Post) {
        failure.visibility = View.GONE
        lookup = rows.videos.start(post, object : ApiCall.Listener<VideoLookup.Video> {
            override fun onSuccess(result: VideoLookup.Video) {
                if (this@PostVideo.post?.id == post.id) {
                    lookup = null
                    // Also makes the list start it.
                    row.bindingAdapter?.notifyItemChanged(row.bindingAdapterPosition, PostRow.CHANGE)
                }
            }

            override fun onFailure(reason: LoadFailure) {
                if (this@PostVideo.post?.id == post.id) {
                    lookup = null
                    failure.visibility = View.VISIBLE
                }
            }
        })
    }

    override fun recycle() {
        lookup?.cancel()
        lookup = null
        post = null
        address = null
        video.recycle(rows.glide)
    }

    private fun rememberPlace() {
        container?.savePlaybackInfo(playerOrder, currentPlaybackInfo)
    }

    // What the list asks for

    override fun getPlayerView(): View = player

    override fun getPlayerOrder() = row.bindingAdapterPosition

    override fun getCurrentPlaybackInfo(): PlaybackInfo = helper?.latestPlaybackInfo ?: PlaybackInfo()

    override fun initialize(container: Container, playbackInfo: PlaybackInfo) {
        val address = address ?: return
        this.container = container
        val helper = this.helper ?: ExoPlayerViewHelper(this, address, null, rows.exoCreator).also {
            it.addEventListener(PlayerListener(it))
            this.helper = it
        }
        helper.initialize(container, playbackInfo)
    }

    private inner class PlayerListener(private val helper: ExoPlayerViewHelper) : Playable.DefaultEventListener() {
        override fun onTracksChanged(tracks: Tracks) {
            if (tracks.containsType(C.TRACK_TYPE_AUDIO)) {
                if (settings.rememberMuting) {
                    VideoMuteState.get()?.let { isMuted = it }
                }
                helper.volume = if (isMuted) 0f else 1f
                video.showSound(isMuted)
            } else {
                video.showSound(null)
            }
        }

        override fun onVideoSizeChanged(size: VideoSize) = video.onVideoSizeChanged(size)

        override fun onRenderedFirstFrame() = video.onRenderedFirstFrame(rows.glide)
    }

    override fun play() {
        val helper = helper ?: return
        val staysPaused = isPausedByUser && !isPlaying
        helper.play()
        if (staysPaused) {
            // Only shows the picture at which the user stopped it.
            helper.pause()
            helper.volume = if (isMuted) 0f else 1f
        }
    }

    override fun pause() {
        helper?.pause()
    }

    override fun isPlaying() = helper?.isPlaying == true

    override fun release() {
        helper?.release()
        helper = null
        container = null
        isPausedByUser = false
    }

    override fun wantsToPlay() = rows.canPlayVideos && address != null
            && ToroUtil.visibleAreaOffset(this, row.itemView.parent) >= settings.autoplayVisibleArea
}

/** The list looks for players among the rows themselves. */
internal class PostVideoRow(rows: PostRows, view: ViewGroup, layout: Int, private val video: PostVideo) :
    PostRow(rows, view, layout, video), ToroPlayer by video {
    init {
        video.row = this
    }
}
