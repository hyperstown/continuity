package eu.toldi.infinityforlemmy.post.row

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.user.NameWriter
import eu.toldi.infinityforlemmy.user.Role
import eu.toldi.infinityforlemmy.utils.Utils

/** Where a post is from: its community and its author, who are a tap away. */
internal class PostHeader(private val row: PostRow, view: View, isCompact: Boolean) {
    private val rows = row.rows
    private val look = rows.look
    private val icon: ImageView = view.findViewById(R.id.post_icon)
    private val community: TextView = view.findViewById(R.id.post_community)
    private val author: TextView = view.findViewById(R.id.post_author)
    private val pin: ImageView = view.findViewById(R.id.post_pin)
    private val names = NameWriter(rows.activity, rows.settings.displayNames, rows.settings.hideInstances, rows.settings.marksNewAccounts)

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
        names.writeCommunity(community, post.subredditName, post.subredditNamePrefixed, post.isCommunityMarked)
        val roles = listOfNotNull(Role.ADMIN.takeIf { post.isAdmin }, Role.MODERATOR.takeIf { post.isModerator })
        names.writeAuthor(author, post.authorInfo, roles, post.isAuthorBot, post.isAuthorBanned)

        val isPinnedHere = post.isFeaturedInCommunity && rows.place != PostRows.Place.FEED
        pin.visibility = if (post.isFeaturedOnInstance || isPinnedHere) View.VISIBLE else View.GONE
        pin.setColorFilter(if (post.isFeaturedOnInstance) look.moderator else look.pin)
    }
}
