package eu.toldi.infinityforlemmy.post.row

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import com.google.android.material.card.MaterialCardView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.SwipeAction
import eu.toldi.infinityforlemmy.markdown.TitleMarkdown
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.MagnetLink

/** A post in a list or on its own screen. The layouts share their parts, but not every layout has all of them. */
open class PostRow internal constructor(internal val rows: PostRows, view: ViewGroup, private val layout: Int, private val media: PostMedia?) :
    RecyclerView.ViewHolder(view) {

    /** What the row shows now. */
    var post: Post? = null
        private set

    private val look = rows.look
    private val settings = rows.settings
    private val isCompact = layout == PostRows.LAYOUT_COMPACT
    private val isGallery = layout == PostRows.LAYOUT_GALLERY
    private val isScreen = layout == PostRows.LAYOUT_SCREEN

    private val title: TextView = view.findViewById(R.id.post_title)
    private val text: TextView? = view.findViewById(R.id.post_text)
    private val link: TextView? = view.findViewById(R.id.post_link)
    private val mediaFrame: ViewGroup = view.findViewById(R.id.post_media)
    private val mediaCard: View? = view.findViewById(R.id.post_media_card)
    private val header = if (isGallery) null else PostHeader(this, view.findViewById(R.id.post_header), isCompact)
    private val labels = if (isGallery) null else PostLabels(this, view, isCompact)
    private val buttons = if (isGallery) null else
        PostButtons(view.findViewById(R.id.post_buttons), look, look.button, settings, rows.actions, rows.listener::openComments)
    private val page = if (isScreen) PostPage(this, view.findViewById(R.id.post_page)) else null
    private val body = if (isScreen) PostBody(this, view.findViewById(R.id.post_body)) else null

    init {
        look.apply(title, look.title, look.titleTypeface)
        text?.let { look.apply(it, look.content, look.contentTypeface) }
        link?.let {
            look.apply(it, look.secondary)
            it.setOnClickListener { post?.let(rows::openMedia) }
        }
        view.findViewById<View>(R.id.post_divider)?.let {
            it.setBackgroundColor(look.divider)
            it.visibility = if (!isCompact || settings.compactDividers) View.VISIBLE else View.GONE
        }
        if (isCompact) {
            mediaFrame.layoutParams.width = rows.thumbnailSize
            mediaFrame.layoutParams.height = rows.thumbnailSize
        }
        if (isCompact && settings.compactThumbnailOnTheLeft) {
            val columns: LinearLayout = view.findViewById(R.id.post_columns)
            columns.removeView(mediaFrame)
            columns.addView(mediaFrame, 0)
            (mediaFrame.layoutParams as ViewGroup.MarginLayoutParams).apply {
                marginStart = marginEnd
                marginEnd = 0
            }
        }
        if (isScreen) {
            view.setBackgroundColor(look.background)
        } else {
            val opensMedia = isGallery && settings.galleryClickOpensMedia
            view.setOnClickListener { post?.let(if (opensMedia) rows::openMedia else rows::openPost) }
            view.setOnLongClickListener {
                if (isCompact && settings.compactLongPressHidesButtons) toggleButtons() else openMenu()
                true
            }
        }
        if (media != null && media !is PostGallery) {
            val opensPost = isGallery && !settings.galleryClickOpensMedia
            mediaFrame.setOnClickListener { post?.let(if (opensPost) rows::openPost else rows::openMedia) }
            mediaFrame.setOnLongClickListener { openMenu() }
        }
    }

    /** Whether swiping the row sideways can mean one of the user's swipe actions. */
    fun canSwipe() = !isGallery && !isScreen && media?.isTouched != true

    fun bind(post: Post) {
        val isOther = this.post?.id != post.id
        this.post = post
        val isRead = post.isRead && !isScreen
        title.text = TitleMarkdown.read(post.title, rows.activity)
        title.setTextColor(if (isRead) look.readTitle else look.title)
        setBackground(isRead)
        header?.bind(post)
        labels?.bind(post)
        page?.bind(post)
        body?.bind(post)
        buttons?.bind(post)
        if (isCompact && isOther) {
            buttons?.isShown = !settings.compactButtonsHidden
        }

        link?.let {
            it.text = when {
                isGallery && media != null -> null
                post.postType == Post.LINK_TYPE || post.postType == Post.NO_PREVIEW_LINK_TYPE ->
                    MagnetLink.nameOf(post.url) ?: Uri.parse(post.url).host?.removePrefix("www.")
                // Nothing else tells that there is more than a text.
                isGallery && post.postType != Post.TEXT_TYPE -> rows.activity.getString(PostLabels.nameOf(post.postType))
                else -> null
            }
            it.visibility = if (it.text.isEmpty()) View.GONE else View.VISIBLE
        }
        text?.let {
            // Where there is a picture, the text is only on the post's own screen.
            val isShown = !settings.hideText && (post.postType == Post.TEXT_TYPE || post.postType == Post.NO_PREVIEW_LINK_TYPE)
            it.text = if (isShown) post.selfTextPlainTrimmed else null
            it.setTextColor(if (isRead) look.readContent else look.content)
            it.visibility = if (it.text.isEmpty()) View.GONE else View.VISIBLE
        }
        mediaFrame.visibility = if (media == null) View.GONE else View.VISIBLE
        mediaCard?.visibility = mediaFrame.visibility
        media?.bind(post)
        if (isGallery) {
            title.visibility = if (media == null) View.VISIBLE else View.GONE
            itemView.contentDescription = if (media == null) null else title.text
        }
    }

    fun runSwipeAction(action: SwipeAction) {
        val post = post ?: return
        val actions = rows.actions
        when (action) {
            SwipeAction.UPVOTE -> actions.vote(post, 1)
            SwipeAction.DOWNVOTE -> if (actions.canDownvote()) actions.vote(post, -1)
            SwipeAction.REPLY -> actions.comment(post)
            SwipeAction.SAVE -> actions.setSaved(post, !post.isSaved)
            SwipeAction.SHARE -> actions.share(post)
            SwipeAction.HIDE -> actions.setHidden(post, !post.isHidden)
            SwipeAction.FOLD_THREAD, SwipeAction.NONE -> Unit
        }
    }

    fun recycle() {
        media?.recycle()
    }

    private fun setBackground(isRead: Boolean) {
        if (isScreen) {
            return
        }
        val isFilled = layout == PostRows.LAYOUT_CARD_3
        val color = when {
            isFilled -> if (isRead) look.readFilledBackground else look.filledBackground
            else -> if (isRead) look.readBackground else look.background
        }
        if (itemView is MaterialCardView) {
            itemView.backgroundTintList = PostLook.tint(color)
        } else {
            itemView.setBackgroundColor(color)
        }
    }

    private fun openMenu(): Boolean {
        post?.let(rows.listener::openMenu)
        return true
    }

    private fun toggleButtons() {
        (itemView.parent as? ViewGroup)?.let { TransitionManager.beginDelayedTransition(it, AutoTransition()) }
        buttons?.let { it.isShown = !it.isShown }
    }

    companion object {
        /** Tells the list that something about a post has changed, which its row takes over without an animation. */
        @JvmField
        val CHANGE = Any()
    }
}
