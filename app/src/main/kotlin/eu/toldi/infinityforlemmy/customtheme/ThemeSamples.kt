package eu.toldi.infinityforlemmy.customtheme

import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Fold
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Mark
import eu.toldi.infinityforlemmy.inbox.ConversationModel.Line
import eu.toldi.infinityforlemmy.inbox.PrivateMessage
import eu.toldi.infinityforlemmy.post.ParsePost
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONObject

/**
 * Made-up posts, comments and messages that have something of every colour in a theme.
 *
 * @param account the full name of whoever looks at them
 */
class ThemeSamples(val account: String, private val title: String, private val text: String, private val comment: String) {
    private companion object {
        const val HOST = "lemmy.example"
        const val TIME = "2024-01-01T12:00:00Z"
        const val POST_AUTHOR = 2
        val community = mapOf("id" to 1, "name" to "community", "title" to "Community", "actor_id" to "https://$HOST/c/community")
    }

    private fun person(id: Int, name: String, host: String = HOST) =
        mapOf("id" to id, "name" to name, "actor_id" to "https://$host/u/$name")

    private val self = LemmyUtils.splitFullName(account).let { (name, host) -> person(1, name, host) }
    private val postAuthor = person(POST_AUTHOR, "author")
    private val someone = person(5, "user")

    val posts: List<Post>
        get() = listOf(
            post(1, mapOf("body" to text, "featured_community" to true), mapOf("my_vote" to 1, "creator_is_moderator" to true)),
            post(2, mapOf("body" to text, "nsfw" to true, "locked" to true), mapOf("read" to true, "my_vote" to -1, "creator_is_admin" to true)),
            post(3, mapOf("url" to "https://join-lemmy.org"), emptyMap()),
        )

    private fun post(id: Int, values: Map<String, Any>, state: Map<String, Any>) = ParsePost.parseBasicData(JSONObject(mapOf(
        "post" to mapOf("id" to id, "name" to title, "ap_id" to "https://$HOST/post/$id", "published" to TIME) + values,
        "creator" to postAuthor,
        "community" to community,
        "counts" to mapOf("comments" to 60, "upvotes" to 3, "downvotes" to 1),
    ) + state))

    /** One below the other, by everybody who can be told apart. */
    val comments: List<DiscussionLine>
        get() = listOf(
            line(0, postAuthor, state = mapOf("my_vote" to 1)),
            line(1, person(3, "admin"), state = mapOf("creator_is_admin" to true)),
            line(2, person(4, "moderator"), state = mapOf("creator_is_moderator" to true, "my_vote" to -1)),
            line(3, self),
            line(4, someone),
            line(5, someone, mark = Mark.OPENED),
            line(6, someone, mark = Mark.UNREAD),
            line(7, someone, mark = Mark.NEW),
            line(0, someone, fold = Fold.ALL),
        ).mapIndexed { number, line -> line.copy(comment = line.comment.copy(id = number)) }

    private fun line(depth: Int, author: Map<String, Any>, fold: Fold = Fold.OPEN, mark: Mark = Mark.NONE, state: Map<String, Any> = emptyMap()) =
        DiscussionLine.Shown(Comment.read(JSONObject(mapOf(
            "comment" to mapOf("id" to 1, "path" to "0.1", "content" to comment, "published" to TIME, "ap_id" to "https://$HOST/comment/1"),
            "creator" to author,
            "post" to mapOf("id" to 1, "name" to title, "creator_id" to POST_AUTHOR),
            "community" to community,
            "counts" to mapOf("upvotes" to 3, "downvotes" to 1, "child_count" to 7),
        ) + state)), depth, fold, mark)

    val messages: List<Line>
        get() = listOf(message(1, someone, self), message(2, self, someone))

    private fun message(id: Int, author: Map<String, Any>, recipient: Map<String, Any>) = Line.Message(PrivateMessage.read(JSONObject(mapOf(
        "private_message" to mapOf("id" to id, "content" to comment, "published" to TIME, "read" to true, "deleted" to false),
        "creator" to author,
        "recipient" to recipient,
    ))), true)
}
