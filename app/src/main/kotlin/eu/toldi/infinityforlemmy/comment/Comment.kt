package eu.toldi.infinityforlemmy.comment

import eu.toldi.infinityforlemmy.moderation.ModeratorAction
import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.utils.JSONUtils
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONException
import org.json.JSONObject

/**
 * A comment as the instance shows it to the account. A change makes a new one.
 *
 * @property path the ids of the comments that it is below, from the top, and its own
 * @property community the full name
 * @property communityTitle the display name
 * @property edited when it was changed last, or 0
 * @property upvotes with the user's own
 * @property downvotes with the user's own
 * @property vote the user's own: 1, 0 or -1
 * @property replies how many comments are below it, deleted ones too
 * @property isDistinguished whether its author speaks as a moderator
 * @property language the id of the language that it is in, or 0 if nobody said so
 * @property link its address on the instance that it is from
 */
data class Comment(
    val id: Int,
    val path: List<Int>,
    val postId: Int,
    val postTitle: String,
    val isPostLocked: Boolean,
    val isPostNsfw: Boolean,
    val communityId: Int,
    val community: String,
    val communityTitle: String,
    val author: BasicUserInfo,
    val text: String,
    val published: Long,
    val edited: Long,
    val upvotes: Int,
    val downvotes: Int,
    val vote: Int,
    val replies: Int,
    val isSaved: Boolean,
    val isDeleted: Boolean,
    val isRemoved: Boolean,
    val isDistinguished: Boolean,
    val isByPostAuthor: Boolean,
    val isByModerator: Boolean,
    val isByAdmin: Boolean,
    val isAuthorBannedFromCommunity: Boolean,
    val isAuthorBannedFromInstance: Boolean,
    val language: Int,
    val link: String,
) {
    /** The comment that this one answers, or null if it answers the post. */
    val parentId: Int? get() = if (path.size > 1) path[path.size - 2] else null

    /** How many comments it is below. */
    val depth: Int get() = path.size - 1

    val score: Int get() = upvotes - downvotes

    /** Whether nobody can read it any more, except perhaps its author and the moderators. */
    val isGone: Boolean get() = isDeleted || isRemoved

    val isAuthorBanned: Boolean get() = isAuthorBannedFromCommunity || isAuthorBannedFromInstance

    /** Whether the account with this full name wrote it; null stands for no account. */
    fun isBy(account: String?) = author.qualifiedName.equals(account, ignoreCase = true)

    /** The comment once the user has voted. */
    fun withVote(vote: Int) = copy(
        vote = vote,
        upvotes = upvotes - count(this.vote, 1) + count(vote, 1),
        downvotes = downvotes - count(this.vote, -1) + count(vote, -1),
    )

    /**
     * The comment once a moderator has done something with it or its author.
     *
     * @param isOn false if it was undone
     * @param isWithContent whether a ban has removed everything that the author has written, too
     */
    fun moderated(action: ModeratorAction, isOn: Boolean, isWithContent: Boolean) = when (action) {
        ModeratorAction.REMOVE -> copy(isRemoved = isOn)
        ModeratorAction.PURGE -> copy(isRemoved = true)
        ModeratorAction.DISTINGUISH -> copy(isDistinguished = isOn)
        ModeratorAction.BAN -> copy(isAuthorBannedFromCommunity = isOn, isRemoved = isRemoved || isOn && isWithContent)
        ModeratorAction.BAN_FROM_INSTANCE -> copy(isAuthorBannedFromInstance = isOn, isRemoved = isRemoved || isOn && isWithContent)
        ModeratorAction.APPOINT -> copy(isByModerator = isOn)
        // Only for posts.
        ModeratorAction.LOCK, ModeratorAction.PIN, ModeratorAction.PIN_ON_INSTANCE -> this
    }

    companion object {
        private fun count(vote: Int, kind: Int) = if (vote == kind) 1 else 0

        /** Reads a comment view, as in the comments of a post, in the inbox or in the results of a search. */
        @JvmStatic
        @Throws(JSONException::class)
        fun read(view: JSONObject): Comment {
            val comment = view.getJSONObject("comment")
            val creator = view.getJSONObject("creator")
            val post = view.getJSONObject("post")
            val community = view.getJSONObject("community")
            val counts = view.getJSONObject("counts")
            return Comment(
                id = comment.getInt("id"),
                // Such as "0.12.34" for comment 34, which answers comment 12
                path = comment.getString("path").split(".").drop(1).map(String::toInt),
                postId = post.getInt("id"),
                postTitle = JSONUtils.text(post, "name"),
                isPostLocked = post.optBoolean("locked"),
                isPostNsfw = post.optBoolean("nsfw"),
                communityId = community.getInt("id"),
                community = LemmyUtils.fullName(community.getString("name"), community.getString("actor_id")),
                communityTitle = JSONUtils.text(community, "title", community.getString("name")),
                author = BasicUserInfo.read(creator),
                text = comment.getString("content"),
                published = LemmyUtils.dateStringToMills(comment.getString("published")),
                edited = LemmyUtils.dateStringToMills(JSONUtils.text(comment, "updated")),
                upvotes = counts.getInt("upvotes"),
                downvotes = counts.getInt("downvotes"),
                vote = view.optInt("my_vote"),
                replies = counts.getInt("child_count"),
                isSaved = view.optBoolean("saved"),
                isDeleted = comment.optBoolean("deleted"),
                isRemoved = comment.optBoolean("removed"),
                isDistinguished = comment.optBoolean("distinguished"),
                isByPostAuthor = creator.getInt("id") == post.getInt("creator_id"),
                isByModerator = view.optBoolean("creator_is_moderator"),
                isByAdmin = view.optBoolean("creator_is_admin"),
                isAuthorBannedFromCommunity = view.optBoolean("creator_banned_from_community"),
                isAuthorBannedFromInstance = creator.optBoolean("banned"),
                language = comment.optInt("language_id"),
                link = comment.getString("ap_id"),
            )
        }

        /** Reads the comment from the answer to a change of it, or to a question for it. */
        @JvmStatic
        @Throws(JSONException::class)
        fun readAnswer(body: String): Comment = read(JSONObject(body).getJSONObject("comment_view"))

        @JvmStatic
        @Throws(JSONException::class)
        fun readList(body: String): List<Comment> {
            val views = JSONObject(body).getJSONArray("comments")
            return List(views.length()) { read(views.getJSONObject(it)) }
        }
    }
}
