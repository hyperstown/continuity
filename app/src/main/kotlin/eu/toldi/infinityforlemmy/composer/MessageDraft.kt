package eu.toldi.infinityforlemmy.composer

import org.json.JSONObject

/** A private message that has not been sent, in the form in which [Drafts] keep it. */
class MessageDraft(val recipient: String, val text: String) {
    companion object {
        private const val RECIPIENT = "recipient"
        private const val TEXT = "text"

        fun read(content: String): MessageDraft {
            val stored = JSONObject(content)
            return MessageDraft(stored.optString(RECIPIENT), stored.optString(TEXT))
        }
    }

    fun write(): String = JSONObject().put(RECIPIENT, recipient).put(TEXT, text).toString()
}
