package eu.toldi.infinityforlemmy.post.row

import android.view.View
import androidx.core.view.children
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import com.google.android.exoplayer2.ExoPlayer
import eu.toldi.infinityforlemmy.media.VideoPlayers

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
    }

    private val choice = Runnable { choose() }
    private var isWaiting = false
    private var isInFront = false
    private var player: ExoPlayer? = null
    /** The one that has the player. */
    private var current: PostVideo? = null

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
    }

    /** Those in the list's rows, from the first to the last. */
    private fun getVideos() = list.children.map(list::getChildViewHolder).filterIsInstance<PostVideoRow>().sortedBy { it.layoutPosition }
        .map(PostVideoRow::video).toList()

    /** Also stops the one that played before. */
    internal fun play(video: PostVideo) {
        if (video !== current) {
            current?.let(::takePlayerFrom)
            current = video
            video.setPlayer(player ?: players.create().also { player = it })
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

    override fun onResume(owner: LifecycleOwner) {
        isInFront = true
        getVideos().forEach(PostVideo::tryAgain)
        chooseSoon()
    }

    override fun onPause(owner: LifecycleOwner) {
        isInFront = false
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
