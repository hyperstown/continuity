package eu.toldi.infinityforlemmy.post.row

import android.content.Intent
import android.net.Uri
import android.util.DisplayMetrics
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity
import eu.toldi.infinityforlemmy.activities.ViewImageOrGifActivity
import eu.toldi.infinityforlemmy.activities.ViewRedditGalleryActivity
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity
import eu.toldi.infinityforlemmy.activities.ViewVideoActivity
import eu.toldi.infinityforlemmy.network.FitWithin
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.PostActions
import eu.toldi.infinityforlemmy.post.PostSettings
import eu.toldi.infinityforlemmy.post.VideoLookup
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import eu.toldi.infinityforlemmy.videoautoplay.ExoCreator
import java.util.Locale

/** Makes the rows for posts and has what they share. */
class PostRows(
    internal val activity: BaseActivity,
    internal val glide: RequestManager,
    internal val actions: PostActions,
    internal val exoCreator: ExoCreator,
    internal val videos: VideoLookup,
    internal val place: Place,
    /** Whether a tap on a label asks for only such posts. */
    internal val isFilteredByLabels: Boolean,
    settings: PostSettings,
    internal val listener: Listener,
) {
    enum class Place {
        /** A list of posts from many communities. */
        FEED,
        /** A list of a community's posts. */
        COMMUNITY,
        /** The post's own screen. */
        SCREEN,
    }

    /** What happens after a tap depends on the screen. */
    interface Listener {
        fun openPost(post: Post)

        /** The button with the number of comments. */
        fun openComments(post: Post)

        /** Everything that can be done with the post. */
        fun openMenu(post: Post)

        /** @param type one of the types in [Post] */
        fun showOnly(type: Int)

        fun showOnlyNsfw()
    }

    /** Rows that exist already do not take over new settings. */
    var settings: PostSettings = settings
        set(value) {
            field = value
            downsampling = FitWithin(value.maxResolution)
        }

    /** Whether videos may play now. */
    var canPlayVideos = true

    internal val look = PostLook(activity)
    internal val galleryPages = RecyclerView.RecycledViewPool()
    internal var downsampling = FitWithin(settings.maxResolution)
        private set
    /** About as wide as the pictures in the rows, in pixels. */
    internal var width = 0
        private set

    private val metrics: DisplayMetrics = activity.resources.displayMetrics
    @Suppress("DEPRECATION")
    private val locale: Locale = activity.resources.configuration.locale
    private var hasOpenedScreen = false

    internal fun pixels(dp: Int) = (dp * metrics.density).toInt()

    // How a post is shown

    internal val isGalleryLayout get() = settings.layout == LAYOUT_GALLERY && place != Place.SCREEN

    /** The height of all pictures, if the user wants them to have the same. */
    internal val fixedHeight: Int?
        get() = when {
            !settings.fixedHeight -> null
            isGalleryLayout -> width
            else -> pixels(400)
        }

    internal fun blurs(post: Post) = post.isNSFW && settings.blurNsfw
            && !(settings.showNsfwInNsfwCommunities && post.isCommunityNsfw && place != Place.FEED)

    /** Whether the post's video or GIF moves without a tap. */
    internal fun plays(post: Post) = settings.autoplay && !settings.dataSaving && (settings.autoplayNsfw || !post.isNSFW) && !blurs(post)

    /** Whether only an icon stands in for the post's picture. */
    internal fun hidesPreview(post: Post) = settings.dataSaving && (settings.disablePreviews
            || settings.disableVideoPreviews && (post.postType == Post.VIDEO_TYPE || post.postType == Post.GIF_TYPE))

    /** The picture to show for a post, or null if it has none or an icon has to do. */
    internal fun getPicture(post: Post, isSmall: Boolean): Picture? =
        if (hidesPreview(post)) null else Picture.of(post, isSmall, settings.dataSaving, blurs(post), plays(post))

    internal fun describeTime(millis: Long): String =
        if (settings.elapsedTime) Utils.getElapsedTime(activity, millis) else Utils.getFormattedTime(locale, millis, settings.timeFormat)

    // Making rows

    private enum class Media { NONE, PICTURE, GALLERY, VIDEO }

    private fun getLayout(post: Post): Int {
        val isLink = post.postType == Post.LINK_TYPE || post.postType == Post.NO_PREVIEW_LINK_TYPE
        return when {
            place == Place.SCREEN -> LAYOUT_SCREEN
            isLink && settings.linkLayout >= 0 && settings.layout != LAYOUT_GALLERY -> settings.linkLayout
            else -> settings.layout
        }
    }

    private fun getMedia(post: Post, layout: Int) = when {
        // All of these rows are the same, so that they can take each other's place.
        layout == LAYOUT_COMPACT -> Media.PICTURE
        post.postType == Post.TEXT_TYPE -> Media.NONE
        // This layout has titles only for those that are nothing without it.
        layout == LAYOUT_GALLERY && getPicture(post, false) == null -> Media.NONE
        // The text shows it.
        layout == LAYOUT_SCREEN && post.isMediaInText -> Media.NONE
        post.postType == Post.GALLERY_TYPE && !hidesPreview(post) -> Media.GALLERY
        post.postType == Post.VIDEO_TYPE && layout != LAYOUT_GALLERY && plays(post) -> Media.VIDEO
        else -> Media.PICTURE
    }

    /** Rows of the same type can show each other's posts. */
    internal fun getType(post: Post?): Int {
        val layout = post?.let(::getLayout) ?: settings.layout
        val media = post?.let { getMedia(it, layout) } ?: Media.NONE
        return layout * Media.values().size + media.ordinal
    }

    internal fun create(parent: ViewGroup, type: Int): PostRow {
        val columns = if (place == Place.SCREEN) 1 else settings.columns
        width = (if (parent.width > 0) parent.width else metrics.widthPixels) / columns
        val layout = type / Media.values().size
        val media = Media.values()[type % Media.values().size]
        val inflater = LayoutInflater.from(parent.context)
        val view = inflater.inflate(when (layout) {
            LAYOUT_COMPACT -> R.layout.item_post_compact
            LAYOUT_GALLERY -> R.layout.item_post_gallery
            LAYOUT_CARD_2 -> R.layout.item_post_card_2
            LAYOUT_CARD_3 -> R.layout.item_post_card_3
            LAYOUT_SCREEN -> R.layout.item_post_screen
            else -> R.layout.item_post_card
        }, parent, false) as ViewGroup
        val frame: ViewGroup = view.findViewById(R.id.post_media)
        return when (media) {
            Media.NONE -> PostRow(this, view, layout, null)
            Media.PICTURE -> {
                val format = when (layout) {
                    LAYOUT_COMPACT -> PictureFrame.Format.THUMBNAIL
                    LAYOUT_SCREEN -> PictureFrame.Format.WHOLE
                    else -> PictureFrame.Format.IN_LIST
                }
                if (layout != LAYOUT_COMPACT) {
                    inflater.inflate(R.layout.post_picture, frame)
                }
                PostRow(this, view, layout, PostPicture(this, frame, format))
            }
            Media.GALLERY -> {
                inflater.inflate(R.layout.post_gallery, frame)
                PostRow(this, view, layout, PostGallery(this, frame))
            }
            Media.VIDEO -> {
                inflater.inflate(if (settings.legacyVideoControls) R.layout.post_video_legacy else R.layout.post_video, frame)
                PostVideoRow(this, view, layout, PostVideo(this, frame))
            }
        }
    }

    // Opening other screens

    /** Has to be called whenever the screen with the rows is in front again. */
    fun onResume() {
        hasOpenedScreen = false
    }

    /** Opens another screen, but not twice if the user taps twice. */
    fun open(intent: Intent) {
        if (!hasOpenedScreen) {
            hasOpenedScreen = true
            activity.startActivity(intent)
        }
    }

    internal fun openPost(post: Post) {
        actions.markAsRead(post)
        listener.openPost(post)
    }

    internal fun openCommunity(post: Post) = open(ViewSubredditDetailActivity.intent(activity, post.subredditNamePrefixed))

    internal fun openAuthor(post: Post) = open(ViewUserDetailActivity.intent(activity, post.authorNamePrefixed))

    internal fun openVideo(post: Post, position: Long) {
        actions.markAsRead(post)
        open(ViewVideoActivity.createIntent(activity, post).putExtra(ViewVideoActivity.EXTRA_PROGRESS_SECONDS, position))
    }

    internal fun openMedia(post: Post) = openMedia(post, 0)

    /** @param page which picture of a gallery to start with */
    internal fun openMedia(post: Post, page: Int) {
        val intent = when (post.postType) {
            Post.TEXT_TYPE -> return openPost(post)
            Post.VIDEO_TYPE -> return openVideo(post, 0)
            Post.IMAGE_TYPE, Post.GIF_TYPE -> {
                val isGif = post.postType == Post.GIF_TYPE
                Intent(activity, ViewImageOrGifActivity::class.java)
                    .putExtra(if (isGif) ViewImageOrGifActivity.EXTRA_GIF_URL_KEY else ViewImageOrGifActivity.EXTRA_IMAGE_URL_KEY,
                        if (isGif) post.videoUrl else post.url)
                    .putExtra(ViewImageOrGifActivity.EXTRA_FILE_NAME_KEY, "${post.subredditName}-${post.id}.${if (isGif) "gif" else "jpg"}")
                    .putExtra(ViewImageOrGifActivity.EXTRA_POST_TITLE_KEY, post.title)
                    .putExtra(ViewImageOrGifActivity.EXTRA_SUBREDDIT_OR_USERNAME_KEY, post.subredditName)
                    .putExtra(ViewImageOrGifActivity.EXTRA_IS_NSFW, post.isNSFW)
            }
            Post.GALLERY_TYPE -> Intent(activity, ViewRedditGalleryActivity::class.java)
                .putParcelableArrayListExtra(ViewRedditGalleryActivity.EXTRA_REDDIT_GALLERY, post.gallery)
                .putExtra(ViewRedditGalleryActivity.EXTRA_SUBREDDIT_NAME, post.subredditName)
                .putExtra(ViewRedditGalleryActivity.EXTRA_IS_NSFW, post.isNSFW)
                .putExtra(ViewRedditGalleryActivity.EXTRA_GALLERY_ITEM_INDEX, page)
            else -> Intent(activity, LinkResolverActivity::class.java).setData(Uri.parse(post.url))
                .putExtra(LinkResolverActivity.EXTRA_IS_NSFW, post.isNSFW)
        }
        actions.markAsRead(post)
        open(intent)
    }

    internal companion object {
        const val LAYOUT_COMPACT = SharedPreferencesUtils.POST_LAYOUT_COMPACT
        const val LAYOUT_GALLERY = SharedPreferencesUtils.POST_LAYOUT_GALLERY
        const val LAYOUT_CARD_2 = SharedPreferencesUtils.POST_LAYOUT_CARD_2
        const val LAYOUT_CARD_3 = SharedPreferencesUtils.POST_LAYOUT_CARD_3
        const val LAYOUT_SCREEN = 5
    }
}
