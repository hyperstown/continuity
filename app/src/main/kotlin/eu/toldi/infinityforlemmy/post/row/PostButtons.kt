package eu.toldi.infinityforlemmy.post.row

import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.ButtonRow
import eu.toldi.infinityforlemmy.customviews.VoteButtons
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.PostActions
import eu.toldi.infinityforlemmy.post.PostSettings

/**
 * The buttons below a post, and how others voted.
 *
 * @param color of all icons and numbers but the user's own vote
 * @param openComments what the button with their number does
 */
internal class PostButtons(
    private val bar: ButtonRow,
    look: PostLook,
    private val color: Int,
    settings: PostSettings,
    actions: PostActions,
    openComments: (Post) -> Unit,
) {
    private var post: Post? = null
    private val upvote: MaterialButton = bar.findViewById(R.id.post_upvote)
    private val score: TextView = bar.findViewById(R.id.post_score)
    private val downvote: MaterialButton = bar.findViewById(R.id.post_downvote)
    private val downvotes: TextView = bar.findViewById(R.id.post_downvotes)
    private val comments: MaterialButton = bar.findViewById(R.id.post_comments)
    private val save: MaterialButton = bar.findViewById(R.id.post_save)
    private val share: MaterialButton = bar.findViewById(R.id.post_share)
    private val votes = VoteButtons(upvote, score, downvote, downvotes, VoteButtons.Look(
        plain = color,
        upvoted = look.upvoted,
        downvoted = look.downvoted,
        hasDownvotes = !settings.hideDownvotes,
        isCounted = !settings.hideVotes,
        isExact = settings.absoluteVotes,
        isSeparate = settings.separateVotes,
    )) { vote -> post?.let { actions.vote(it, vote) } }

    init {
        bar.optional = listOf(share, save)
        if (settings.voteButtonsOnTheRight) {
            val space = bar.findViewById<View>(R.id.post_buttons_space)
            bar.removeAllViews()
            listOf(share, save, comments, space, upvote, score, downvote, downvotes).forEach(bar::addView)
        }
        comments.isVisible = !settings.hideComments
        for (text in listOf(score, downvotes, comments)) {
            look.apply(text, color)
        }
        for (button in listOf(comments, share)) {
            button.iconTint = PostLook.tint(color)
        }

        comments.setOnClickListener { post?.let(openComments) }
        save.setOnClickListener { post?.let { actions.setSaved(it, !it.isSaved) } }
        share.setOnClickListener { post?.let(actions::share) }
        share.setOnLongClickListener {
            post?.let(actions::copyLink)
            true
        }
    }

    fun bind(post: Post) {
        this.post = post
        // The post counts the votes of the others.
        votes.bind(post.voteType, post.upvotes + if (post.voteType > 0) 1 else 0, post.downvotes + if (post.voteType < 0) 1 else 0)
        comments.text = if (post.newComments in 1 until post.nComments) {
            bar.context.getString(R.string.comments_and_new, post.nComments, post.newComments)
        } else {
            post.nComments.toString()
        }
        comments.contentDescription = bar.resources.getQuantityString(R.plurals.n_comments, post.nComments, comments.text)

        save.setIconResource(if (post.isSaved) R.drawable.ic_bookmark_grey_24dp else R.drawable.ic_bookmark_border_grey_24dp)
        save.iconTint = PostLook.tint(color)
        save.contentDescription = bar.context.getString(if (post.isSaved) R.string.action_unsave_post else R.string.action_save_post)
    }

    var isShown: Boolean
        get() = bar.isVisible
        set(value) {
            bar.isVisible = value
        }
}
