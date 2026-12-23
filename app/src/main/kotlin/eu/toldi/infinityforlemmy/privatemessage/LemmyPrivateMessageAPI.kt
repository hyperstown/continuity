package eu.toldi.infinityforlemmy.privatemessage

import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.dto.PrivateMessageDTO
import eu.toldi.infinityforlemmy.dto.PrivateMessageReportDTO
import eu.toldi.infinityforlemmy.dto.UserBlockDTO
import eu.toldi.infinityforlemmy.dto.PrivateMessageReadDTO
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit

class LemmyPrivateMessageAPI(val accountName: String?, retrofit: Retrofit?, private val legacyAuth: String?) {
    private val api = retrofit?.create(LemmyAPI::class.java)

    fun fetch(page: Int, peerId: Int?, unreadOnly: Boolean, listener: Result<List<PrivateMessage>>) =
        request(api?.privateMessageList(page, PAGE_SIZE, unreadOnly, legacyAuth, peerId), listener) { json ->
            val rows = json.getJSONArray("private_messages")
            (0 until rows.length()).map { parsePrivateMessage(rows.getJSONObject(it)) }
        }

    fun resolveRecipient(handle: String, listener: Result<Int>) =
        request(api?.userInfo(handle.trim().removePrefix("@"), legacyAuth), listener) { json ->
            json.getJSONObject("person_view").getJSONObject("person").getInt("id")
        }

    fun markRead(id: Int, listener: Result<Boolean>) =
        request(api?.privateMessageMarkAsRead(PrivateMessageReadDTO(id, legacyAuth, true)), listener) {
            it.getJSONObject("private_message_view").getJSONObject("private_message").getBoolean("read")
        }

    fun report(messageId: Int, reason: String, listener: Result<Boolean>) =
        request(api?.privateMessageReport(PrivateMessageReportDTO(messageId, legacyAuth, reason)), listener) {
            it.getJSONObject("private_message_report_view").getJSONObject("private_message_report")
                .getInt("private_message_id") == messageId
        }

    fun block(personId: Int, listener: Result<Boolean>) =
        request(api?.userBlock(UserBlockDTO(personId, true, legacyAuth)), listener) {
            it.getBoolean("blocked") && it.getJSONObject("person_view").getJSONObject("person").getInt("id") == personId
        }

    fun send(recipientId: Int, content: String, listener: Result<PrivateMessage>) =
        request(api?.privateMessageSend(PrivateMessageDTO(recipientId, content, legacyAuth)), listener) {
            parsePrivateMessage(it.getJSONObject("private_message_view"))
        }

    interface Result<T> {
        fun success(value: T)
        fun failure()
    }

    private fun <T> request(call: Call<String>?, listener: Result<T>, parse: (JSONObject) -> T): Call<String>? {
        if (call == null || accountName.isNullOrEmpty()) {
            listener.failure()
            return null
        }
        call.enqueue(object : Callback<String> {
            override fun onFailure(call: Call<String>, error: Throwable) {
                if (!call.isCanceled) listener.failure()
            }

            override fun onResponse(call: Call<String>, response: Response<String>) {
                if (call.isCanceled) return
                val value = response.body()?.takeIf { response.isSuccessful }?.let {
                    runCatching { parse(JSONObject(it)) }.getOrNull()
                }
                if (value == null) listener.failure() else listener.success(value)
            }
        })
        return call
    }

    companion object {
        const val PAGE_SIZE = 25
    }

    private fun parsePrivateMessage(jsonObject: JSONObject): PrivateMessage {

        val privateMessage = jsonObject.getJSONObject("private_message")
        val creator = jsonObject.getJSONObject("creator")
        val recipient = jsonObject.getJSONObject("recipient")
        val updated = privateMessage.optString("updated").takeUnless { privateMessage.isNull("updated") }

        return PrivateMessage(
            id = privateMessage.getInt("id"),
            creatorId = privateMessage.getInt("creator_id"),
            recipientId = privateMessage.getInt("recipient_id"),
            content = privateMessage.getString("content"),
            deleted = privateMessage.getBoolean("deleted"),
            read = privateMessage.getBoolean("read"),
            published = LemmyUtils.dateStringToMills(privateMessage.getString("published")),
            updated = updated?.let(LemmyUtils::dateStringToMills),
            creatorName = creator.getString("name"),
            creatorAvatar = creator.optString("avatar", ""),
            creatorQualifiedName = LemmyUtils.actorID2FullName(creator.getString("actor_id")),
            recipientName = recipient.getString("name"),
            recipientAvatar = recipient.optString("avatar", ""),
            recipientQualifiedName = LemmyUtils.actorID2FullName(recipient.getString("actor_id"))
        )
    }
}