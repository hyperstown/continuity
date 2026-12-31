package eu.toldi.infinityforlemmy.post.row

import android.view.View
import androidx.core.view.children
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.Player
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.media.MediaLookup
import eu.toldi.infinityforlemmy.media.VideoPlayers
import eu.toldi.infinityforlemmy.media.VideoPreloader
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils

/**
 * Plays the videos in a list of posts, one at a time: when the list comes to rest, the first one of which enough can be seen. It goes on for
 * as long as that is so. The list has a single player, which goes from row to row.
 *
 * @param screen has the list. Nothing plays while something else is in front of it.
 */
class Autoplay(private val list: RecyclerView, screen: LifecycleOwner, internal val players: VideoPlayers) : DefaultLifecycleObserver {
    private companion object {
        /** Rows often come and go together. In milliseconds. */
        const val DELAY = 50L

        // What is loaded in advance: the next videos, unless they are many rows away
        const val VIDEOS_AHEAD = 2
        const val ROWS_AHEAD = 15
        // How far to go into files that only come as a whole, in bytes
        const val REACH_ON_WIFI = 25L shl 20
        const val REACH_ELSEWHERE = 10L shl 20
    }

    /** The list's posts, if it has some whose videos can be loaded before they are in view. */
    var posts: PostListAdapter? = null

    private val choice = Runnable { choose() }
    private var isWaiting = false
    private var isInFront = false
    private var player: ExoPlayer? = null
    /** The one that has the player. */
    private var current: PostVideo? = null
    /** Posts whose videos had to be looked up in advance. */
    private val lookedUp = HashSet<Int>()

    init {
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(list: RecyclerView, state: Int) = chooseSoon()
        })
        list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> chooseSoon() }
        list.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) = chooseSoon()

            override fun onChildViewDetachedFromWindow(view: View) {
                (list.getChildViewHolder(view) as? PostVideoRow)?.video?.let {
                    takePlayerFrom(it)
                    it.startOver()
                }
                chooseSoon()
            }
        })
        screen.lifecycle.addObserver(this)
    }

    /** To be called when something has changed that could mean another video. */
    internal fun chooseSoon() {
        if (!isWaiting) {
            isWaiting = true
            list.postDelayed(choice, DELAY)
        }
    }

    private fun choose() {
        isWaiting = false
        if (!isInFront || list.scrollState != RecyclerView.SCROLL_STATE_IDLE) {
            return
        }
        val animator = list.itemAnimator
        if (animator != null && animator.isRunning) {
            // The rows are still on their way to their places.
            animator.isRunning { chooseSoon() }
            return
        }
        val videos = getVideos().filter(PostVideo::wantsToPlay)
        val next = current?.takeIf(videos::contains) ?: videos.firstOrNull()
        if (next != null) play(next) else player?.pause()
        loadAhead()
    }

    /** Those in the list's rows, from the first to the last. */
    private fun getVideos() = list.children.map(list::getChildViewHolder).filterIsInstance<PostVideoRow>().sortedBy { it.layoutPosition }
        .map(PostVideoRow::video).toList()

    /** Also stops the one that played before. */
    internal fun play(video: PostVideo) {
        if (video !== current) {
            current?.let(::takePlayerFrom)
            current = video
            video.setPlayer(player ?: createPlayer().also { player = it })
        }
        video.play()
    }

    internal fun takePlayerFrom(video: PostVideo) {
        if (video === current) {
            current = null
            video.setPlayer(null)
            player?.stop()
            player?.clearMediaItems()
        }
    }

    private fun createPlayer() = players.create(isInList = true).apply {
        addListener(object : Player.Listener {
            override fun onIsLoadingChanged(isLoading: Boolean) {
                if (!isLoading) {
                    chooseSoon()
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_BUFFERING) {
                    // It needs the whole network.
                    players.preloader.stop()
                }
            }
        })
    }

    // Loading in advance

    /** Goes on with the next videos as soon as the one that plays has enough. */
    private fun loadAhead() {
        val posts = posts ?: return
        val player = player
        if (current != null && player != null && (player.isLoading || player.playbackState == Player.STATE_BUFFERING)) {
            return
        }
        val rows = list.children.map(list::getChildViewHolder).filterIsInstance<PostRow>().toList()
        val reach = getReach(posts.rows.settings.preloading)
        if (reach == 0L || rows.isEmpty()) {
            players.preloader.stop()
            return
        }
        val playing = rows.find { it is PostVideoRow && it.video === current }
        val first = playing?.layoutPosition?.plus(1) ?: rows.minOf(PostRow::getLayoutPosition)
        val next = posts.findPlayers(first, rows.maxOf(PostRow::getLayoutPosition) + ROWS_AHEAD).take(VIDEOS_AHEAD)
        // Rows look up their own.
        next.find { post -> post.videoUrl == null && rows.none { it.post?.id == post.id } }?.let { lookUp(it, posts.rows.videos) }
        players.preloader.load(next.mapNotNull { post -> post.videoUrl?.let { VideoPreloader.Video(it, post.url.orEmpty()) } }, reach)
    }

    /** @return 0 if nothing may be loaded in advance now */
    private fun getReach(preloading: String): Long {
        val isOnWifi = Utils.getConnectedNetwork(list.context) == Utils.NETWORK_TYPE_WIFI
        return when {
            preloading == SharedPreferencesUtils.VIDEO_AUTOPLAY_VALUE_NEVER -> 0
            isOnWifi -> REACH_ON_WIFI
            preloading == SharedPreferencesUtils.VIDEO_AUTOPLAY_VALUE_ALWAYS_ON -> REACH_ELSEWHERE
            else -> 0
        }
    }

    private fun lookUp(post: Post, videos: MediaLookup) {
        if (lookedUp.add(post.id)) {
            videos.start(post, object : ApiCall.Listener<MediaLookup.Found> {
                override fun onSuccess(result: MediaLookup.Found) = chooseSoon()

                // The row tries again.
                override fun onFailure(reason: LoadFailure) = Unit
            })
        }
    }

    // The screen

    override fun onResume(owner: LifecycleOwner) {
        isInFront = true
        getVideos().forEach(PostVideo::tryAgain)
        chooseSoon()
    }

    override fun onPause(owner: LifecycleOwner) {
        isInFront = false
        players.preloader.stop()
        // Devices can only play a few videos at once, and the screens above and below may have some, too.
        player?.stop()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        list.removeCallbacks(choice)
        current?.let(::takePlayerFrom)
        player?.release()
        player = null
    }
}
