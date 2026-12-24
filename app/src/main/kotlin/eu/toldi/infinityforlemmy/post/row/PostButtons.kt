package eu.toldi.infinityforlemmy.post.row

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.VoteButtons
import eu.toldi.infinityforlemmy.post.Post

/** The buttons below a post, and how others voted. */
internal class PostButtons(private val row: PostRow, private val bar: ViewGroup) {
    private val rows = row.rows
    private val look = rows.look
    private val settings = rows.settings
    private val upvote: MaterialButton = bar.findViewById(R.id.post_upvote)
    private val score: TextView = bar.findViewById(R.id.post_score)
    private val downvote: MaterialButton = bar.findViewById(R.id.post_downvote)
    private val downvotes: TextView = bar.findViewById(R.id.post_downvotes)
    private val comments: MaterialButton = bar.findViewById(R.id.post_comments)
    private val save: MaterialButton = bar.findViewById(R.id.post_save)
    private val share: MaterialButton = bar.findViewById(R.id.post_share)
    private val votes = VoteButtons(upvote, score, downvote, downvotes, VoteButtons.Look(
        plain = look.button,
        upvoted = look.upvoted,
        downvoted = look.downvoted,
        hasDownvotes = !settings.hideDownvotes,
        isCounted = !settings.hideVotes,
        isExact = settings.absoluteVotes,
        isSeparate = settings.separateVotes,
    )) { vote -> row.post?.let { rows.actions.vote(it, vote) } }

    init {
        if (settings.voteButtonsOnTheRight) {
            val space = bar.findViewById<View>(R.id.post_buttons_space)
            bar.removeAllViews()
            listOf(share, save, comments, space, upvote, score, downvote, downvotes).forEach(bar::addView)
        }
        comments.isVisible = !settings.hideComments
        for (text in listOf(score, downvotes, comments)) {
            look.apply(text, look.button)
        }
        for (button in listOf(comments, share)) {
            button.iconTint = PostLook.tint(look.button)
        }

        comments.setOnClickListener { row.post?.let(rows.listener::openComments) }
        save.setOnClickListener { row.post?.let { rows.actions.setSaved(it, !it.isSaved) } }
        share.setOnClickListener { row.post?.let(rows.actions::share) }
        share.setOnLongClickListener {
            row.post?.let(rows.actions::copyLink)
            true
        }
    }

    fun bind(post: Post) {
        // The post counts the votes of the others.
        votes.bind(post.voteType, post.upvotes + if (post.voteType > 0) 1 else 0, post.downvotes + if (post.voteType < 0) 1 else 0)
        comments.text = if (post.newComments in 1 until post.nComments) {
            rows.activity.getString(R.string.comments_and_new, post.nComments, post.newComments)
        } else {
            post.nComments.toString()
        }
        comments.contentDescription = rows.activity.resources.getQuantityString(R.plurals.n_comments, post.nComments, comments.text)

        save.setIconResource(if (post.isSaved) R.drawable.ic_bookmark_grey_24dp else R.drawable.ic_bookmark_border_grey_24dp)
        save.iconTint = PostLook.tint(look.button)
        save.contentDescription = rows.activity.getString(if (post.isSaved) R.string.action_unsave_post else R.string.action_save_post)
    }

    var isShown: Boolean
        get() = bar.isVisible
        set(value) {
            bar.isVisible = value
        }
}
