package eu.toldi.infinityforlemmy.inbox

import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.utils.JSONUtils
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONException
import org.json.JSONObject

/**
 * A private message as the instance shows it to the account. A change makes a new one.
 *
 * @property edited when it was changed last, or 0
 * @property isRead whether its recipient has read it
 * @property isDeleted whether its author has taken it back. The instance then leaves it out of its lists.
 */
data class PrivateMessage(
    val id: Int,
    val author: BasicUserInfo,
    val recipient: BasicUserInfo,
    val text: String,
    val published: Long,
    val edited: Long,
    val isRead: Boolean,
    val isDeleted: Boolean,
) {
    /** Whether the account with this full name wrote it. */
    fun isBy(account: String?) = author.qualifiedName.equals(account, ignoreCase = true)

    /** Whether the account with this full name has got it. People can write to themselves. */
    fun isTo(account: String?) = recipient.qualifiedName.equals(account, ignoreCase = true)

    fun isUnreadBy(account: String?) = !isRead && !isDeleted && isTo(account)

    /** Whom the account has exchanged it with. */
    fun peerOf(account: String?) = if (isBy(account)) recipient else author

    companion object {
        /** Reads a private message view. */
        @JvmStatic
        @Throws(JSONException::class)
        fun read(view: JSONObject): PrivateMessage {
            val message = view.getJSONObject("private_message")
            return PrivateMessage(
                id = message.getInt("id"),
                author = BasicUserInfo.read(view.getJSONObject("creator")),
                recipient = BasicUserInfo.read(view.getJSONObject("recipient")),
                text = message.getString("content"),
                published = LemmyUtils.dateStringToMills(message.getString("published")),
                edited = LemmyUtils.dateStringToMills(JSONUtils.text(message, "updated")),
                isRead = message.getBoolean("read"),
                isDeleted = message.getBoolean("deleted"),
            )
        }

        /** Reads the message from the answer to something that was done with it. */
        @JvmStatic
        @Throws(JSONException::class)
        fun readAnswer(body: String): PrivateMessage = read(JSONObject(body).getJSONObject("private_message_view"))

        @JvmStatic
        @Throws(JSONException::class)
        fun readList(body: String): List<PrivateMessage> {
            val views = JSONObject(body).getJSONArray("private_messages")
            return List(views.length()) { read(views.getJSONObject(it)) }
        }
    }
}
