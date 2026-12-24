package eu.toldi.infinityforlemmy.composer

import android.app.Application
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.dto.PrivateMessageDTO
import org.json.JSONObject

/** A private message on its way to the instance. */
class MessageComposerModel(application: Application) : ComposerModel(application) {
    /** @param recipient the full name of a person */
    fun send(recipient: String, text: String, draft: String?) {
        val token = author.value?.accessToken ?: return
        val api = api()!!
        send(api.userInfo(recipient, token), { body -> JSONObject(body).getJSONObject("person_view").getJSONObject("person").getInt("id") },
            R.string.cannot_fetch_user_info) { id ->
            send(api.privateMessageSend(PrivateMessageDTO(id, text, token)), { it }) { conclude(text, draft) }
        }
    }
}
