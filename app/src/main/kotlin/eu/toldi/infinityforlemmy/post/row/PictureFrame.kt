package eu.toldi.infinityforlemmy.post.row

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.StringRes
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.Transformation
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.CenterInside
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.Target
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.PictureView
import eu.toldi.infinityforlemmy.utils.ImageLoadError
import eu.toldi.infinityforlemmy.utils.Utils
import jp.wasabeef.glide.transformations.BlurTransformation
import kotlin.math.abs

/** Shows a picture, that it is loading, or what stands in for it if there is none. */
internal class PictureFrame(private val rows: PostRows, private val frame: ViewGroup, private val format: Format) {
    enum class Format {
        /** As high as the picture needs. */
        WHOLE,
        /** The same, but never higher than the window, or cut to the height that the user wants all pictures to have. */
        IN_LIST,
        /** A small square. */
        THUMBNAIL,
        /** The whole picture in the space that the layout gives it. */
        PAGE,
    }

    private val look = rows.look
    private val placeholder: ImageView = frame.findViewById(R.id.post_placeholder)
    private val view: ImageView = frame.findViewById(R.id.post_picture)
    private val sign: ImageView = frame.findViewById(R.id.post_picture_sign)
    private val progress: ProgressBar = frame.findViewById(R.id.post_picture_progress)
    // There is no room for a text next to the title.
    private val error: TextView? = frame.findViewById(R.id.post_picture_error)

    private val width = if (format == Format.THUMBNAIL) rows.thumbnailSize else rows.width
    /** What to cut the picture to, or null to show it whole. */
    private val height = when (format) {
        Format.THUMBNAIL -> width
        Format.IN_LIST -> rows.fixedHeight
        else -> null
    }
    private var shown: Picture? = null
    private var placeholderIcon = 0

    /** Learns the picture's shape when it is there. */
    var onShapeKnown: ((Float) -> Unit)? = null

    init {
        placeholder.setColorFilter(look.placeholder)
        sign.setColorFilter(look.sign)
        sign.backgroundTintList = PostLook.tint(look.signBackground)
        progress.indeterminateTintList = PostLook.tint(look.accent)
        if (format == Format.THUMBNAIL) {
            // Their backgrounds have round corners.
            placeholder.backgroundTintList = PostLook.tint(look.placeholderBackground)
            view.backgroundTintList = PostLook.tint(look.placeholderBackground)
            view.clipToOutline = true
        } else {
            placeholder.setBackgroundColor(look.placeholderBackground)
        }
        if (format == Format.IN_LIST) {
            view.maxHeight = rows.activity.resources.displayMetrics.heightPixels
        } else if (format == Format.PAGE) {
            view.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT
        }
        error?.let {
            look.apply(it, look.secondary)
            it.setCompoundDrawablesRelativeWithIntrinsicBounds(null,
                Utils.getTintedDrawable(rows.activity, R.drawable.ic_error_outline_black_24dp, look.secondary), null, null)
            it.setOnClickListener { _ ->
                ImageLoadError.onTap(it)
                // What the user may have agreed to is about this address.
                shown?.let { picture -> load(picture, listOf(picture.original) + (picture.sources - picture.original)) }
            }
        }
    }

    /**
     * @param name what a screen reader calls it if its author has not described it
     * @param signIcon tells what kind of media it stands for, 0 for none
     * @param placeholderIcon takes its place if there is nothing to load
     */
    fun show(picture: Picture?, @StringRes name: Int, signIcon: Int, placeholderIcon: Int) {
        this.placeholderIcon = placeholderIcon
        if (picture != null && picture == shown) {
            return
        }
        recycle()
        shown = picture
        placeholder.contentDescription = rows.activity.getString(name)
        if (picture == null) {
            showPlaceholder()
            return
        }
        placeholder.visibility = View.GONE
        view.visibility = View.VISIBLE
        view.contentDescription = picture.description.orEmpty().ifEmpty { placeholder.contentDescription }
        sign.visibility = if (signIcon == 0) View.GONE else View.VISIBLE
        sign.setImageResource(signIcon)
        setShape(when {
            height != null -> height.toFloat() / width
            else -> SHAPES.get(picture.original) ?: picture.shape
        })
        load(picture, picture.sources)
    }

    /** Has to be called when the view is to show something else or nothing. */
    fun recycle() {
        shown = null
        rows.glide.clear(view)
    }

    private fun showPlaceholder() {
        placeholder.visibility = View.VISIBLE
        placeholder.setImageResource(placeholderIcon)
        view.visibility = View.GONE
        sign.visibility = View.GONE
        progress.visibility = View.GONE
        error?.visibility = View.GONE
        frame.minimumHeight = 0
    }

    private fun setShape(shape: Float) {
        val picture = view as? PictureView ?: return
        if (format != Format.PAGE) {
            picture.shape = shape
            // So that the spinner and an error have some room.
            frame.minimumHeight = if (shape > 0) 0 else rows.pixels(150)
        }
    }

    private fun load(picture: Picture, sources: List<Any>) {
        progress.visibility = View.VISIBLE
        error?.visibility = View.GONE
        val options = getOptions(picture)
        var request: RequestBuilder<Drawable>? = null
        for (source in sources.asReversed()) {
            val current = rows.glide.load(source).apply(options).listener(getListener(picture, isLast = request == null))
            request?.let(current::error)
            request = current
        }
        request?.into(view)
    }

    private fun getOptions(picture: Picture): RequestOptions {
        val fitting: Transformation<Bitmap> = if (height != null) CenterCrop() else CenterInside()
        var options = RequestOptions()
        options = if (picture.isBlurred) {
            options.transform(fitting, BlurTransformation(50, if (format == Format.THUMBNAIL) 2 else 10))
        } else {
            options.transform(fitting)
        }
        options = if (height != null) {
            options.override(width, height)
        } else {
            options.override(width, Target.SIZE_ORIGINAL).downsample(rows.downsampling)
        }
        return if (picture.isMoving) options else options.dontAnimate()
    }

    private fun getListener(picture: Picture, isLast: Boolean) = object : RequestListener<Drawable> {
        override fun onResourceReady(resource: Drawable, model: Any?, target: Target<Drawable>?, dataSource: DataSource?,
                                     isFirstResource: Boolean): Boolean {
            progress.visibility = View.GONE
            if (height == null && resource.intrinsicWidth > 0) {
                val shape = resource.intrinsicHeight.toFloat() / resource.intrinsicWidth
                // The blurred picture is much smaller, so its shape is less exact.
                val isNew = abs(shape - ((view as? PictureView)?.shape ?: 0f)) > shape * if (picture.isBlurred) 0.1f else 0.01f
                if (isNew) {
                    setShape(shape)
                }
                if (!picture.isBlurred) {
                    SHAPES.put(picture.original, shape)
                }
                onShapeKnown?.invoke(shape)
            }
            return false
        }

        override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>?, isFirstResource: Boolean): Boolean {
            if (!isLast) {
                return false
            }
            progress.visibility = View.GONE
            if (error == null || model !is String) {
                // Nobody promised this picture.
                showPlaceholder()
            } else {
                ImageLoadError.show(error, picture.original)
            }
            return false
        }
    }

    private companion object {
        /** Heights divided by widths, by address, so that a picture has its place at once when it comes back. */
        val SHAPES = LruCache<String, Float>(500)
    }
}
