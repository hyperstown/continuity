package eu.toldi.infinityforlemmy.post.row

import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import eu.toldi.infinityforlemmy.DualBadgeDrawable
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.user.UserTags
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import eu.toldi.infinityforlemmy.utils.Utils

/** Where a post is from: its community and its author, who are a tap away. */
internal class PostHeader(private val row: PostRow, view: View, isCompact: Boolean) {
    private val rows = row.rows
    private val look = rows.look
    private val icon: ImageView = view.findViewById(R.id.post_icon)
    private val community: TextView = view.findViewById(R.id.post_community)
    private val author: TextView = view.findViewById(R.id.post_author)
    private val pin: ImageView = view.findViewById(R.id.post_pin)

    /** Whether the icon is the author's. In a community, the community's own says nothing. */
    private val showsAuthor = rows.place == PostRows.Place.COMMUNITY

    init {
        look.apply(community, look.community)
        look.apply(author, look.author)
        community.setOnClickListener { row.post?.let(rows::openCommunity) }
        author.setOnClickListener { row.post?.let(rows::openAuthor) }
        icon.setOnClickListener { row.post?.let(if (showsAuthor) rows::openAuthor else rows::openCommunity) }
        if (isCompact) {
            (if (showsAuthor) community else author).visibility = View.GONE
        }

        view.findViewById<ImageView>(R.id.post_more).apply {
            setColorFilter(look.button)
            setOnClickListener { row.post?.let(rows.listener::openMenu) }
        }
    }

    fun bind(post: Post) {
        Utils.showIcon(icon, if (showsAuthor) post.authorIconUrl else post.subredditIconUrl)
        community.text = describe(community, post.subredditName, post.subredditNamePrefixed, look.community)

        val color = when {
            post.isAdmin -> look.admin
            post.isModerator -> look.moderator
            else -> look.author
        }
        author.setTextColor(color)
        author.text = SpannableStringBuilder(UserTags.display(rows.activity,
            describe(author, post.author, post.authorNamePrefixed, color), post.authorNamePrefixed)).apply {
            if (post.isAuthorBot) {
                append(" · ").append(rows.activity.getString(R.string.badge_bot))
            }
            if (post.isAuthorBanned) {
                append(" · ").append(rows.activity.getString(R.string.badge_banned))
            }
        }
        author.setCompoundDrawablesRelativeWithIntrinsicBounds(getBadge(post), null, null, null)

        val isPinnedHere = post.isFeaturedInCommunity && rows.place != PostRows.Place.FEED
        pin.visibility = if (post.isFeaturedOnInstance || isPinnedHere) View.VISIBLE else View.GONE
        pin.setColorFilter(if (post.isFeaturedOnInstance) look.moderator else look.pin)
    }

    /** The name, shortened so that the instance stays readable, and the instance. */
    private fun describe(view: TextView, displayName: String, fullName: String, color: Int): CharSequence {
        val (name, instance) = LemmyUtils.splitFullName(fullName)
        val shown = if (rows.settings.displayNames) displayName else name
        if (rows.settings.hideInstances || instance.isEmpty()) {
            return shown
        }
        val text = SpannableStringBuilder(TextUtils.ellipsize(shown, view.paint, rows.pixels(170).toFloat(), TextUtils.TruncateAt.END))
        val start = text.length
        text.append("@").append(instance)
        text.setSpan(ForegroundColorSpan(PostLook.darker(color)), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    private fun getBadge(post: Post): Drawable? {
        fun badge(color: Int) = Utils.getTintedDrawable(rows.activity, R.drawable.ic_verified_user_14dp, color)
        return when {
            post.isAdmin && post.isModerator -> DualBadgeDrawable(badge(look.admin), badge(look.moderator))
            post.isAdmin -> badge(look.admin)
            post.isModerator -> badge(look.moderator)
            else -> null
        }
    }
}
