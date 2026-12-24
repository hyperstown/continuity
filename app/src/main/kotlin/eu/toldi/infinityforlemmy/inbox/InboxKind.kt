package eu.toldi.infinityforlemmy.inbox

import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.dto.PrivateMessageReadDTO
import eu.toldi.infinityforlemmy.dto.ReadCommentDTO
import eu.toldi.infinityforlemmy.dto.ReadMessageDTO
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONException
import org.json.JSONObject
import retrofit2.Call

/**
 * What an instance keeps for a person to read. It has a list of its own for each kind, with the newest first.
 *
 * @property key what an answer calls the list. The app also tells the kinds apart by it where it stores something
 * @param entry what an answer calls the part of something in the list that says when it came, and whether it is read
 */
enum class InboxKind(val key: String, private val entry: String) {
    /** A comment that answers a post or a comment of the user. */
    REPLY("replies", "comment_reply") {
        override fun request(api: LemmyAPI, page: Int, isUnreadOnly: Boolean, token: String?): Call<String> =
            api.userReplies("New", page, PAGE_SIZE, isUnreadOnly, token)

        override fun mark(api: LemmyAPI, id: Int, isRead: Boolean, token: String?): Call<String> =
            api.commentMarkAsRead(ReadCommentDTO(id, isRead, token))
    },

    /** A comment that names the user. */
    MENTION("mentions", "person_mention") {
        override fun request(api: LemmyAPI, page: Int, isUnreadOnly: Boolean, token: String?): Call<String> =
            api.userMentions("New", page, PAGE_SIZE, isUnreadOnly, token)

        override fun mark(api: LemmyAPI, id: Int, isRead: Boolean, token: String?): Call<String> =
            api.userMentionMarkAsRead(ReadMessageDTO(id, isRead, token))
    },

    /** Unless it asks for the unread ones, a request also gets what the user has sent. */
    MESSAGE("private_messages", "private_message") {
        override fun request(api: LemmyAPI, page: Int, isUnreadOnly: Boolean, token: String?): Call<String> =
            api.privateMessageList(page, PAGE_SIZE, isUnreadOnly, token, null)

        override fun mark(api: LemmyAPI, id: Int, isRead: Boolean, token: String?): Call<String> =
            api.privateMessageMarkAsRead(PrivateMessageReadDTO(id, token, isRead))
    };

    abstract fun request(api: LemmyAPI, page: Int, isUnreadOnly: Boolean, token: String?): Call<String>

    /** Marks one of them as read or unread. */
    abstract fun mark(api: LemmyAPI, id: Int, isRead: Boolean, token: String?): Call<String>

    /**
     * A page of the list.
     *
     * @property hasMore whether the list goes on after it
     */
    class Page(val items: List<InboxItem>, val hasMore: Boolean)

    /** @param account the full name of the account that has asked; what it wrote itself is left out */
    @Throws(JSONException::class)
    fun read(body: String, account: String?): Page {
        val views = JSONObject(body).getJSONArray(key)
        val items = (0 until views.length()).mapNotNull { read(views.getJSONObject(it), account) }
        return Page(items, views.length() >= PAGE_SIZE)
    }

    private fun read(view: JSONObject, account: String?): InboxItem? {
        if (this == MESSAGE) {
            return PrivateMessage.read(view).takeIf { it.isTo(account) }?.let(InboxItem::Message)
        }
        val entry = view.getJSONObject(entry)
        return InboxItem.Notice(this, entry.getInt("id"), LemmyUtils.dateStringToMills(entry.getString("published")),
            entry.getBoolean("read"), Comment.read(view))
    }

    companion object {
        /** How many things a page has, unless it is the last one. */
        const val PAGE_SIZE = 25
    }
}
