package eu.toldi.infinityforlemmy.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.databinding.PageVideoBinding
import eu.toldi.infinityforlemmy.media.VideoModel
import eu.toldi.infinityforlemmy.utils.LemmyImage

/** A video in the viewer. Its controls are the viewer's. */
class VideoFragment : MediaPageFragment() {
    private lateinit var views: PageVideoBinding
    private lateinit var video: VideoModel
    private var isStarted = false

    override val isZoomed get() = views.videoZoom.isZoomed

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        video = ViewModelProvider(this)[VideoModel::class.java]
        views = PageVideoBinding.inflate(inflater, container, false)
        (requireActivity() as BaseActivity).typeface?.let(views.videoFailure::setTypeface)
        views.videoZoom.onTap = ::toggleBars
        views.videoFailure.setOnClickListener {
            if (model.lookUpAgain()) {
                views.videoFailure.isVisible = false
                views.videoProgress.isVisible = true
            } else {
                video.start()
            }
        }
        video.player.setVideoTextureView(views.videoPicture)
        return views.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        model.media.observe(viewLifecycleOwner) { list ->
            val media = list?.getOrNull(index) ?: return@observe
            view.contentDescription = media.caption.ifEmpty { null }
            val position = model.takePosition(index)
            video.open(media.address, model.isNsfw, position)
            if (position == 0L && video.isShown.value != true) {
                LemmyImage.still(media.address, LemmyImage.STILL)?.let { Glide.with(this).load(it).into(views.videoStill) }
            }
        }
        video.isShown.observe(viewLifecycleOwner) { views.videoStill.isVisible = !it }
        model.page.observe(viewLifecycleOwner) { startOrStop() }
        model.failure.observe(viewLifecycleOwner) { showState() }
        video.isLoading.observe(viewLifecycleOwner) { showState() }
        video.hasFailed.observe(viewLifecycleOwner) { showState() }
        video.shape.observe(viewLifecycleOwner, views.videoFrame::setAspectRatio)
        video.isPlaying.observe(viewLifecycleOwner) { view.keepScreenOn = it }
    }

    private fun showState() {
        val hasFailed = video.hasFailed.value == true
        views.videoFailure.isVisible = hasFailed
        views.videoProgress.isVisible = !hasFailed && video.isLoading.value == true
    }

    /** Only the video in front of the user plays. */
    private fun startOrStop() {
        if (model.page.value != index) {
            stop()
        } else if (isStarted) {
            video.start()
            model.video.value = video
        }
    }

    private fun stop() {
        video.stop()
        if (model.video.value === video) {
            model.video.value = null
        }
    }

    override fun onStart() {
        super.onStart()
        isStarted = true
        startOrStop()
    }

    override fun onPause() {
        super.onPause()
        if (requireActivity().isFinishing) {
            // The list below plays it as soon as it is in front, which is before this screen stops.
            video.stop()
        }
    }

    override fun onStop() {
        super.onStop()
        isStarted = false
        // It goes on while the screen turns.
        if (!requireActivity().isChangingConfigurations) {
            video.stop()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        video.player.clearVideoTextureView(views.videoPicture)
        if (!requireActivity().isChangingConfigurations) {
            stop()
        }
    }
}
