package eu.toldi.infinityforlemmy.post.row

import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import eu.toldi.infinityforlemmy.CustomTextView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.ShapedRecyclerView
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.MediaKind
import kotlin.math.roundToInt

/** The pictures and videos of a post, next to each other. */
internal class PostGallery(private val rows: PostRows, frame: ViewGroup) : PostMedia {
    private val pages: ShapedRecyclerView = frame.findViewById(R.id.post_gallery_pages)
    private val position: CustomTextView = frame.findViewById(R.id.post_gallery_position)
    private val adapter = Pages()
    private var post: Post? = null
    private var pictures: List<Picture?> = emptyList()
    override var isTouched = false
        private set

    init {
        rows.look.applyToChip(position, rows.look.signBackground to rows.look.sign)
        pages.layoutManager = LinearLayoutManager(rows.activity, RecyclerView.HORIZONTAL, false)
        pages.setRecycledViewPool(rows.galleryPages)
        PagerSnapHelper().attachToRecyclerView(pages)
        pages.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = showPosition()
        })
        pages.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(recyclerView: RecyclerView, event: MotionEvent): Boolean {
                // Neither the row nor the screen follow the finger then.
                rows.activity.holdStillDuring(event)
                isTouched = event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL
                return false
            }

            override fun onTouchEvent(recyclerView: RecyclerView, event: MotionEvent) {
                onInterceptTouchEvent(recyclerView, event)
            }
        })
    }

    override fun bind(post: Post) {
        this.post = post
        val isBlurred = rows.blurs(post)
        val plays = rows.plays(post)
        val pictures = post.gallery.map { Picture.of(it, rows.settings.dataSaving, isBlurred, plays) }
        if (pictures == this.pictures) {
            return
        }
        this.pictures = pictures
        // Also goes back to the first page.
        pages.adapter = adapter
        setShape(1f)
        showPosition()
    }

    override fun recycle() {
        post = null
        pictures = emptyList()
        // The pages let go of their pictures, too.
        pages.adapter = null
        isTouched = false
    }

    /** All pages have the same height, which the first picture decides. */
    private fun setShape(shape: Float) {
        pages.shape = rows.fixedHeight?.let { it.toFloat() / rows.width } ?: shape.coerceIn(0.5f, 1.5f)
    }

    private fun showPosition() {
        val width = pages.width.coerceAtLeast(1)
        val page = (pages.computeHorizontalScrollOffset().toFloat() / width).roundToInt()
        position.text = rows.activity.getString(R.string.image_index_in_gallery, page + 1, pictures.size)
    }

    private inner class Pages : RecyclerView.Adapter<Page>() {
        override fun getItemCount() = pictures.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Page(LayoutInflater.from(parent.context).inflate(R.layout.item_post_gallery_page, parent, false) as ViewGroup, rows)

        override fun onBindViewHolder(page: Page, position: Int) {
            page.itemView.setOnClickListener {
                post?.let { rows.openMedia(it, page.bindingAdapterPosition.coerceAtLeast(0)) }
            }
            page.itemView.setOnLongClickListener {
                post?.let(rows.listener::openMenu)
                true
            }
            page.frame.onShapeKnown = if (position == 0) { shape ->
                // This can be called while the page is laid out.
                pages.post {
                    if (page.bindingAdapterPosition == 0) {
                        setShape(shape)
                    }
                }
            } else null
            val isVideo = post?.gallery?.getOrNull(position)?.kind == MediaKind.VIDEO
            page.frame.show(pictures[position], if (isVideo) R.string.post_type_video else R.string.post_type_image,
                if (isVideo) R.drawable.ic_play_circle_36dp else 0, if (isVideo) R.drawable.ic_outline_video_24dp else R.drawable.ic_image_24dp)
        }

        override fun onViewRecycled(page: Page) = page.frame.recycle()
    }

    /** The galleries of a list share these. */
    class Page(view: ViewGroup, rows: PostRows) : RecyclerView.ViewHolder(view) {
        val frame = PictureFrame(rows, view, PictureFrame.Format.PAGE)
    }
}
