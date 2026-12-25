package eu.toldi.infinityforlemmy.moderation

import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.APPOINT
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.BAN
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.BAN_FROM_INSTANCE
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.DISTINGUISH
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.LOCK
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.PIN
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.PIN_ON_INSTANCE
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.PURGE
import eu.toldi.infinityforlemmy.moderation.ModeratorAction.REMOVE
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.user.BasicUserInfo

/**
 * A post or a comment as its moderators see it.
 *
 * @property kind [POST] or [COMMENT], as in the paths of Lemmy's API
 * @property text the title of the post, or the whole comment
 * @property community the full name
 * @property isOwn whether the current account wrote it
 * @property done what has been done to it, or to its author, and can be undone
 */
data class ModeratedContent(
    val kind: String,
    val id: Int,
    val text: String,
    val communityId: Int,
    val community: String,
    val author: BasicUserInfo,
    val isOwn: Boolean,
    val done: Set<ModeratorAction>,
) {
    companion object {
        const val POST = "post"
        const val COMMENT = "comment"

        @JvmStatic
        fun of(post: Post, isOwn: Boolean) = ModeratedContent(POST, post.id, post.title, post.communityInfo.id, post.communityInfo.qualifiedName,
            post.authorInfo, isOwn, listOf(REMOVE to post.isRemoved, LOCK to post.isLocked, PIN to post.isFeaturedInCommunity,
                PIN_ON_INSTANCE to post.isFeaturedOnInstance, BAN to post.isAuthorBannedFromCommunity,
                BAN_FROM_INSTANCE to post.isAuthorBannedFromInstance, APPOINT to post.isModerator).filter { it.second }.map { it.first }.toSet())

        fun of(comment: Comment, isOwn: Boolean) = ModeratedContent(COMMENT, comment.id, comment.text, comment.communityId, comment.community,
            comment.author, isOwn, listOf(REMOVE to comment.isRemoved, DISTINGUISH to comment.isDistinguished,
                BAN to comment.isAuthorBannedFromCommunity, BAN_FROM_INSTANCE to comment.isAuthorBannedFromInstance,
                APPOINT to comment.isByModerator).filter { it.second }.map { it.first }.toSet())
    }

    /** What the account that moderates the community can do, or undo. */
    fun getActions(isAdmin: Boolean) = ModeratorAction.values().filter { action ->
        (isAdmin || !action.isForAdmins) && when (action) {
            REMOVE, PURGE -> true
            LOCK, PIN, PIN_ON_INSTANCE -> kind == POST
            // Lemmy only lets moderators distinguish their own comments.
            DISTINGUISH -> kind == COMMENT && isOwn
            BAN, BAN_FROM_INSTANCE, APPOINT -> !isOwn
        }
    }

    /**
     * Writes the request that does something, or that undoes it if it has been done.
     *
     * @param now in milliseconds
     */
    fun write(action: ModeratorAction, decision: Decision, now: Long): ModerationRequest {
        val isDone = action in done
        fun change(path: String, vararg values: Pair<String, Any>) =
            ModerationRequest("$kind/$path", mapOf<String, Any>(kind + "_id" to id) + values)
        return when (action) {
            REMOVE -> change("remove", "removed" to !isDone, *PersonRequests.writeReason(decision).toList().toTypedArray())
            LOCK -> change("lock", "locked" to !isDone)
            PIN -> change("feature", "featured" to !isDone, "feature_type" to "Community")
            PIN_ON_INSTANCE -> change("feature", "featured" to !isDone, "feature_type" to "Local")
            DISTINGUISH -> change("distinguish", "distinguished" to !isDone)
            BAN -> ModerationRequest("community/ban_user",
                PersonRequests.writeBan(author.id, !isDone, decision, now) + ("community_id" to communityId))
            BAN_FROM_INSTANCE -> PersonRequests.ban(author.id, !isDone, decision, now)
            APPOINT -> ModerationRequest("community/mod",
                mapOf("community_id" to communityId, "person_id" to author.id, "added" to !isDone))
            PURGE -> ModerationRequest("admin/purge/$kind", mapOf<String, Any>(kind + "_id" to id) + PersonRequests.writeReason(decision))
        }
    }
}
