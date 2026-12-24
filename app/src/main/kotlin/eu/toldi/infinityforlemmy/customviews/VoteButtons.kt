package eu.toldi.infinityforlemmy.customviews

import android.content.res.ColorStateList
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.utils.Utils

/**
 * The buttons to vote for or against a post or comment, and how many did.
 *
 * @param score counts all votes, or only those for it if the others have their own number
 */
class VoteButtons(
    private val upvote: MaterialButton,
    private val score: TextView,
    private val downvote: MaterialButton,
    private val downvotes: TextView,
    private val look: Look,
    onVote: (Int) -> Unit,
) {
    /**
     * @property plain the colour without a vote of the user
     * @property isCounted whether to say how many voted
     * @property isExact whether to do that without shortening large numbers
     * @property isSeparate whether to count the votes against it on their own
     */
    class Look(
        val plain: Int,
        val upvoted: Int,
        val downvoted: Int,
        val hasDownvotes: Boolean,
        val isCounted: Boolean,
        val isExact: Boolean,
        val isSeparate: Boolean,
    )

    init {
        downvote.isVisible = look.hasDownvotes
        downvotes.isVisible = look.isSeparate && look.isCounted
        if (look.isSeparate) {
            score.minWidth = (32 * score.resources.displayMetrics.density).toInt()
        }
        val votesFor = View.OnClickListener { onVote(1) }
        upvote.setOnClickListener(votesFor)
        score.setOnClickListener(votesFor)
        val votesAgainst = View.OnClickListener { onVote(-1) }
        downvote.setOnClickListener(votesAgainst)
        downvotes.setOnClickListener(votesAgainst)
    }

    /**
     * @param vote the user's own: 1, 0 or -1
     * @param upvotes with the user's own
     * @param downvotes with the user's own
     */
    fun bind(vote: Int, upvotes: Int, downvotes: Int) {
        val upvoteColor = if (vote > 0) look.upvoted else look.plain
        val downvoteColor = if (vote < 0) look.downvoted else look.plain
        show(upvote, vote > 0, upvoteColor, R.drawable.ic_upvote_24dp, R.drawable.ic_upvote_filled_24dp, R.string.upvote, R.string.undo_upvote)
        show(downvote, vote < 0, downvoteColor, R.drawable.ic_downvote_24dp, R.drawable.ic_downvote_filled_24dp, R.string.downvote, R.string.undo_downvote)
        when {
            !look.isCounted -> score.setText(R.string.vote)
            look.isSeparate -> {
                score.text = Utils.getNVotes(look.isExact, upvotes)
                this.downvotes.text = Utils.getNVotes(look.isExact, downvotes)
                this.downvotes.setTextColor(downvoteColor)
            }
            else -> score.text = Utils.getNVotes(look.isExact, upvotes - downvotes)
        }
        score.setTextColor(if (vote < 0 && !look.isSeparate) downvoteColor else upvoteColor)
    }

    private fun show(button: MaterialButton, isCast: Boolean, color: Int, icon: Int, castIcon: Int, action: Int, undoAction: Int) {
        button.setIconResource(if (isCast) castIcon else icon)
        button.iconTint = ColorStateList.valueOf(color)
        button.contentDescription = button.context.getString(if (isCast) undoAction else action)
    }
}
