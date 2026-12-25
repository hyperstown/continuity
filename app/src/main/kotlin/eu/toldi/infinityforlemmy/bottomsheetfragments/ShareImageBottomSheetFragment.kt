package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.comment.row.CommentRow
import eu.toldi.infinityforlemmy.comment.row.CommentRows
import eu.toldi.infinityforlemmy.databinding.ShareImagePreviewBinding
import eu.toldi.infinityforlemmy.media.MediaLookup
import eu.toldi.infinityforlemmy.media.PictureActions
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.PostSettings
import eu.toldi.infinityforlemmy.post.row.PostRows
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named
import kotlin.math.min
import kotlin.math.sqrt

/** Makes a picture of a post, or of a comment and what it answers. The user sees it and chooses what is in it. */
class ShareImageBottomSheetFragment : OptionsBottomSheetFragment() {
    companion object {
        private const val POST = "post"
        private const val COMMENT = "comment"
        private const val HAS_POST = "has_post"
        private const val HAS_TEXT = "has_text"
        private const val HAS_COMMUNITY = "has_community"
        private const val HAS_NAMES = "has_names"
        private const val COMMENTS_ABOVE = "comments_above"

        /** They need 64 MB while the picture is made. */
        private const val MOST_PIXELS = 16_000_000f

        /**
         * @param screen has to be a [PostMenuBottomSheetFragment.Host], and for a comment a [CommentMenuBottomSheetFragment.Host], too
         * @param comment one of the post's, or null for the post itself
         */
        fun show(screen: Fragment, post: Post, comment: Comment? = null) {
            val sheet = ShareImageBottomSheetFragment()
            // The sheet keeps the user's choices there, too: a turn of the screen does not change them.
            sheet.arguments = bundleOf(POST to post, COMMENT to (comment?.id ?: 0), HAS_POST to (comment == null), HAS_TEXT to true,
                HAS_COMMUNITY to true, HAS_NAMES to true, COMMENTS_ABOVE to 0)
            sheet.show(screen.childFragmentManager, null)
        }
    }

    @Inject
    @field:Named("default")
    lateinit var settings: SharedPreferences

    @Inject
    @field:Named("post_details")
    lateinit var screenSettings: SharedPreferences

    @Inject
    @field:Named("nsfw_and_spoiler")
    lateinit var nsfwSettings: SharedPreferences

    @Inject
    @field:Named("post_history")
    lateinit var history: SharedPreferences

    @Inject
    @field:Named("current_account")
    lateinit var currentAccount: SharedPreferences

    @Inject
    lateinit var videos: MediaLookup

    private lateinit var preview: ShareImagePreviewBinding
    private lateinit var post: Post
    private lateinit var posts: PostRows
    /** The comment, after those that it answers. Empty for a post. */
    private var thread = emptyList<Comment>()
    private var comments: CommentRows? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val activity = requireActivity() as BaseActivity
        (activity.application as Infinity).appComponent.inject(this)
        preview = ShareImagePreviewBinding.inflate(inflater, container, false)
        preview.root.strokeColor = activity.customThemeWrapper.dividerColor
        preview.root.setCardBackgroundColor(activity.customThemeWrapper.backgroundColor)

        // What only the graphics card has in its memory cannot be drawn into a picture.
        val glide = Glide.with(this).applyDefaultRequestOptions(RequestOptions().disallowHardwareConfig())
        val screen = requireParentFragment()
        @Suppress("DEPRECATION")
        post = requireArguments().getParcelable(POST)!!
        posts = PostRows(activity, glide, (screen as PostMenuBottomSheetFragment.Host).postActions, null, videos, PostRows.Place.SCREEN, false,
            PostSettings.forScreen(activity, currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null), settings, screenSettings,
                nsfwSettings, history, currentAccount), Still)
        val id = requireArguments().getInt(COMMENT)
        if (id != 0) {
            val host = screen as CommentMenuBottomSheetFragment.Host
            thread = generateSequence(host.findComment(id)) { it.parentId?.let(host::findComment) }.toList().asReversed()
            comments = CommentRows(activity, glide, host.commentActions, CommentRows.Place.DISCUSSION,
                CommentSettings.read(activity, settings, currentAccount).copy(buttonsHidden = true, repeatsLinks = false), mutableSetOf(),
                Still)
        }
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun addOptions() {
        if (comments != null && thread.isEmpty()) {
            // Android has ended the app in the meantime, and the comments are not there yet.
            dismissAllowingStateLoss()
            return
        }
        addView(preview.root)
        showPicture()

        addHeading(getString(R.string.share_image_contents))
        if (thread.isNotEmpty()) {
            addChoice(R.drawable.ic_post_layout_24dp, R.string.settings_category_post_title, HAS_POST)
        }
        if (has(HAS_POST)) {
            if (!post.selfText.isNullOrEmpty()) {
                addChoice(R.drawable.ic_text_face_24dp, R.string.share_image_text, HAS_TEXT)
            }
            addChoice(R.drawable.ic_subreddit_24dp, R.string.community, HAS_COMMUNITY)
        }
        addChoice(R.drawable.ic_account_circle_24dp, R.string.share_image_names, HAS_NAMES)
        val above = requireArguments().getInt(COMMENTS_ABOVE)
        if (above < thread.size - 1) {
            addOption(R.drawable.ic_add_24dp, R.string.share_image_more, closes = false) { change { putInt(COMMENTS_ABOVE, above + 1) } }
        }
        if (above > 0) {
            addOption(R.drawable.ic_horizontal_line_24dp, R.string.share_image_less, closes = false) { change { putInt(COMMENTS_ABOVE, above - 1) } }
        }
        addOption(R.drawable.ic_share_24dp, R.string.share) { share() }
    }

    private fun has(part: String) = requireArguments().getBoolean(part)

    private fun addChoice(icon: Int, title: Int, part: String) = addOption(icon, title, isCurrent = has(part), closes = false) {
        change { putBoolean(part, !has(part)) }
    }

    private fun change(change: Bundle.() -> Unit) {
        requireArguments().change()
        changeOptions()
    }

    private fun showPicture() {
        val picture = preview.picture
        picture.removeAllViews()
        if (has(HAS_POST)) {
            val row = posts.create(picture, posts.getType(post))
            picture.addView(row.itemView)
            row.bind(post)
        }
        thread.takeLast(requireArguments().getInt(COMMENTS_ABOVE) + 1).forEachIndexed { depth, comment ->
            val row = CommentRow(comments!!, picture)
            picture.addView(row.itemView)
            row.bind(DiscussionLine.Shown(comment, depth, DiscussionLine.Fold.OPEN))
        }

        // The other buttons say how many votes and comments there are.
        hide(R.id.post_more, R.id.post_save, R.id.post_share)
        if (!has(HAS_TEXT)) {
            hide(R.id.post_body)
        }
        if (!has(HAS_NAMES)) {
            hide(R.id.post_author, R.id.comment_author, R.id.comment_icon)
        }
        if (!has(HAS_COMMUNITY)) {
            hide(R.id.post_community)
            // The icon belongs to the community.
            if (has(HAS_NAMES)) {
                picture.findViewById<ImageView>(R.id.post_icon)?.let { Utils.showIcon(it, post.authorIconUrl) }
            } else {
                hide(R.id.post_header)
            }
        }
    }

    private fun hide(vararg ids: Int) {
        for (row in preview.picture.children) {
            ids.forEach { row.findViewById<View>(it)?.isVisible = false }
        }
    }

    private fun share() {
        val picture = try {
            draw(preview.picture)
        } catch (e: OutOfMemoryError) {
            Toast.makeText(activity, R.string.cannot_save_image, Toast.LENGTH_SHORT).show()
            return
        }
        PictureActions(requireActivity() as BaseActivity).share(picture, thread.lastOrNull()?.let { "comment-${it.id}" } ?: "post-${post.id}")
    }

    /** A very long text becomes smaller, so that there is enough memory for it. */
    private fun draw(view: View): Bitmap {
        val scale = min(1f, sqrt(MOST_PIXELS / view.width / view.height))
        val picture = Bitmap.createBitmap((view.width * scale).toInt(), (view.height * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.drawColor((requireActivity() as BaseActivity).customThemeWrapper.backgroundColor)
        canvas.scale(scale, scale)
        view.draw(canvas)
        return picture
    }

    /** The rows in the picture do not do anything. */
    private object Still : PostRows.Listener, CommentRows.Listener {
        override fun openPost(post: Post) = Unit

        override fun openComments(post: Post) = Unit

        override fun openMenu(post: Post) = Unit

        override fun showOnly(type: Int) = Unit

        override fun showOnlyNsfw() = Unit

        override fun open(comment: Comment) = Unit

        override fun openMenu(comment: Comment) = Unit

        override fun toggle(comment: Comment) = Unit
    }
}
