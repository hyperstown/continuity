package eu.toldi.infinityforlemmy.post.row

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.Utils

/** The buttons below a post, and how others voted. */
internal class PostButtons(private val row: PostRow, private val bar: ViewGroup) {
    private val rows = row.rows
    private val look = rows.look
    private val settings = rows.settings
    private val upvote: MaterialButton = bar.findViewById(R.id.post_upvote)
    /** All votes together, or the upvotes if both kinds are counted separately. */
    private val score: TextView = bar.findViewById(R.id.post_score)
    private val downvote: MaterialButton = bar.findViewById(R.id.post_downvote)
    private val downvotes: TextView = bar.findViewById(R.id.post_downvotes)
    private val comments: MaterialButton = bar.findViewById(R.id.post_comments)
    private val save: MaterialButton = bar.findViewById(R.id.post_save)
    private val share: MaterialButton = bar.findViewById(R.id.post_share)

    init {
        if (settings.voteButtonsOnTheRight) {
            val space = bar.findViewById<View>(R.id.post_buttons_space)
            bar.removeAllViews()
            listOf(share, save, comments, space, upvote, score, downvote, downvotes).forEach(bar::addView)
        }
        show(downvote, !settings.hideDownvotes)
        show(downvotes, settings.separateVotes && !settings.hideVotes)
        show(comments, !settings.hideComments)
        if (settings.separateVotes) {
            score.minWidth = rows.pixels(32)
        }
        for (text in listOf(score, downvotes, comments)) {
            look.apply(text, look.button)
        }
        for (button in listOf(comments, share)) {
            button.iconTint = PostLook.tint(look.button)
        }

        val votesFor = View.OnClickListener { row.post?.let { rows.actions.vote(it, 1) } }
        upvote.setOnClickListener(votesFor)
        score.setOnClickListener(votesFor)
        val votesAgainst = View.OnClickListener { row.post?.let { rows.actions.vote(it, -1) } }
        downvote.setOnClickListener(votesAgainst)
        downvotes.setOnClickListener(votesAgainst)
        comments.setOnClickListener { row.post?.let(rows.listener::openComments) }
        save.setOnClickListener { row.post?.let { rows.actions.setSaved(it, !it.isSaved) } }
        share.setOnClickListener { row.post?.let(rows.actions::share) }
        share.setOnLongClickListener {
            row.post?.let(rows.actions::copyLink)
            true
        }
    }

    fun bind(post: Post) {
        val isUpvoted = post.voteType > 0
        val isDownvoted = post.voteType < 0
        val upvoteColor = if (isUpvoted) look.upvoted else look.button
        val downvoteColor = if (isDownvoted) look.downvoted else look.button
        bindVote(upvote, isUpvoted, upvoteColor, R.drawable.ic_upvote_24dp, R.drawable.ic_upvote_filled_24dp,
            R.string.upvote, R.string.undo_upvote)
        bindVote(downvote, isDownvoted, downvoteColor, R.drawable.ic_downvote_24dp, R.drawable.ic_downvote_filled_24dp,
            R.string.downvote, R.string.undo_downvote)
        // The post counts the votes of the others.
        if (settings.hideVotes) {
            score.setText(R.string.vote)
        } else if (settings.separateVotes) {
            score.text = count(post.upvotes + if (isUpvoted) 1 else 0)
            downvotes.text = count(post.downvotes + if (isDownvoted) 1 else 0)
            downvotes.setTextColor(downvoteColor)
        } else {
            score.text = count(post.score + post.voteType)
        }
        score.setTextColor(if (isDownvoted && !settings.separateVotes) downvoteColor else upvoteColor)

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

    private fun bindVote(button: MaterialButton, isCast: Boolean, color: Int, icon: Int, castIcon: Int, action: Int, undoAction: Int) {
        button.setIconResource(if (isCast) castIcon else icon)
        button.iconTint = PostLook.tint(color)
        button.contentDescription = rows.activity.getString(if (isCast) undoAction else action)
    }

    private fun count(votes: Int): String = Utils.getNVotes(settings.absoluteVotes, votes)

    var isShown: Boolean
        get() = bar.visibility == View.VISIBLE
        set(value) = show(bar, value)

    private fun show(view: View, isShown: Boolean) {
        view.visibility = if (isShown) View.VISIBLE else View.GONE
    }
}
