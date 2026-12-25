package eu.toldi.infinityforlemmy.fragments

import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.target.DrawableImageViewTarget
import com.bumptech.glide.request.transition.Transition
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.databinding.PagePictureBinding
import eu.toldi.infinityforlemmy.media.MovingPicture
import eu.toldi.infinityforlemmy.utils.ImageLoadError
import eu.toldi.infinityforlemmy.utils.LemmyImage
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlin.math.max

/** A picture or an animation in the viewer. */
class PictureFragment : MediaPageFragment() {
    private companion object {
        /** How much a double tap enlarges what is about as wide as the screen anyway. */
        const val DOUBLE_TAP_ZOOM = 2.5f
    }

    @Inject
    lateinit var executor: Executor

    private lateinit var views: PagePictureBinding
    /** Where to load the picture from, the best first. */
    private var addresses = emptyList<String>()
    private var animation: Animatable? = null

    /** Shows still pictures, of which it only keeps those parts in the memory that are on the screen. */
    private val whole get() = views.pictureWhole

    override val isZoomed get() = views.pictureZoom.isZoomed && views.pictureZoom.isVisible || whole.isReady && whole.scale > 1.01f * whole.minScale

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        (requireActivity().application as Infinity).appComponent.inject(this)
        views = PagePictureBinding.inflate(inflater, container, false)
        (requireActivity() as BaseActivity).typeface?.let(views.pictureFailure::setTypeface)
        views.pictureZoom.onTap = ::toggleBars
        whole.setOnClickListener { toggleBars() }
        whole.orientation = SubsamplingScaleImageView.ORIENTATION_USE_EXIF
        // Its own limit can be below what makes a small picture fill the screen. If it was lifted later, the picture would move.
        whole.maxScale = Float.MAX_VALUE
        whole.setDoubleTapZoomStyle(SubsamplingScaleImageView.ZOOM_FOCUS_FIXED)
        views.pictureFailure.setOnClickListener {
            ImageLoadError.onTap(views.pictureFailure)
            load(0)
        }
        return views.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val media = model.media.value?.getOrNull(index) ?: return
        view.contentDescription = media.caption.ifEmpty { null }
        val compressed = LemmyImage.compressed(media.address)
        // The instance also sends pictures that the device does not know in a format that it does.
        addresses = listOf(media.address, compressed).distinct()
        // What the user comes from has loaded this already.
        showWith(Glide.with(this).load(compressed).onlyRetrieveFromCache(true)) {}
        load(0)
    }

    override fun onResume() {
        super.onResume()
        animation?.start()
    }

    override fun onPause() {
        super.onPause()
        animation?.stop()
    }

    private fun load(attempt: Int) {
        views.pictureProgress.isVisible = true
        Glide.with(this).downloadOnly().load(addresses[attempt]).into(object : CustomTarget<File>() {
            override fun onResourceReady(file: File, transition: Transition<in File>?) {
                val moves = MovingPicture.isIn(file)
                when {
                    !moves -> showStill(file, attempt)
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> showMoving(file, attempt)
                    else -> showSimply(file, attempt)
                }
            }

            override fun onLoadFailed(placeholder: Drawable?) = tryNext(attempt)

            override fun onLoadCleared(placeholder: Drawable?) {}
        })
    }

    private fun tryNext(attempt: Int) {
        // Glide does not allow this while it calls back.
        views.root.post {
            if (view == null) {
                return@post
            }
            if (attempt + 1 < addresses.size) {
                load(attempt + 1)
            } else {
                views.pictureProgress.isVisible = false
                ImageLoadError.show(views.pictureFailure, addresses[0])
            }
        }
    }

    private fun showStill(file: File, attempt: Int) {
        whole.setOnImageEventListener(object : SubsamplingScaleImageView.DefaultOnImageEventListener() {
            override fun onReady() = setZoomLevels()

            override fun onImageLoaded() {
                views.pictureProgress.isVisible = false
                views.pictureZoom.isVisible = false
            }

            override fun onImageLoadError(e: Exception) = showSimply(file, attempt)
        })
        whole.isVisible = true
        whole.setImage(ImageSource.uri(Uri.fromFile(file)))
    }

    /** A double tap makes narrow pictures, such as comics, as wide as the screen, and low ones as high. */
    private fun setZoomLevels() {
        val least = whole.minScale
        val filling = max(whole.width.toFloat() / whole.sWidth, whole.height.toFloat() / whole.sHeight)
        val doubleTap = if (filling > 1.5f * least) filling else DOUBLE_TAP_ZOOM * least
        // At least two of the screen's pixels for each of the picture.
        whole.maxScale = max(2 * doubleTap, 2 * resources.displayMetrics.density)
        whole.setDoubleTapZoomScale(doubleTap)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun showMoving(file: File, attempt: Int) = executor.execute {
        val picture = try {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
        } catch (e: IOException) {
            null
        }
        views.root.post {
            if (view == null) {
                return@post
            }
            if (picture == null) {
                tryNext(attempt)
                return@post
            }
            Glide.with(this).clear(views.pictureSimple)
            showSimply(picture)
            views.pictureProgress.isVisible = false
            animation = picture as? Animatable
            if (isResumed) {
                animation?.start()
            }
        }
    }

    private fun showSimply(file: File, attempt: Int) {
        whole.isVisible = false
        showWith(Glide.with(this).load(file)) { isShown ->
            if (isShown) views.pictureProgress.isVisible = false else tryNext(attempt)
        }
    }

    private fun showWith(request: RequestBuilder<Drawable>, onDone: (Boolean) -> Unit) {
        request.into(object : DrawableImageViewTarget(views.pictureSimple) {
            override fun onResourceReady(picture: Drawable, transition: Transition<in Drawable>?) {
                super.onResourceReady(picture, transition)
                showSimply(picture)
                onDone(true)
            }

            override fun onLoadFailed(errorDrawable: Drawable?) = onDone(false)
        })
    }

    private fun showSimply(picture: Drawable) {
        views.pictureZoom.isVisible = true
        views.pictureFrame.setAspectRatio(picture.intrinsicWidth.toFloat() / picture.intrinsicHeight)
        if (views.pictureSimple.drawable !== picture) {
            views.pictureSimple.setImageDrawable(picture)
        }
    }
}
