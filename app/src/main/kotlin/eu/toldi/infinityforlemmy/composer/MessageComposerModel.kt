package eu.toldi.infinityforlemmy.composer

import android.app.Application
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.dto.PrivateMessageDTO
import eu.toldi.infinityforlemmy.dto.PrivateMessageUpdateDTO
import eu.toldi.infinityforlemmy.inbox.MessageActions
import eu.toldi.infinityforlemmy.inbox.PrivateMessage
import eu.toldi.infinityforlemmy.user.BasicUserInfo

/** A private message on its way to the instance. */
class MessageComposerModel(application: Application) : ComposerModel(application) {
    /** @param recipient the full name of a person */
    fun send(recipient: String, text: String, draft: String?) {
        val token = author.value?.accessToken ?: return
        val api = api()!!
        send(api.userInfo(recipient, token), BasicUserInfo::readAnswer, R.string.cannot_fetch_user_info) { person ->
            send(api.privateMessageSend(PrivateMessageDTO(person.id, text, token)), PrivateMessage::readAnswer) { conclude(it, draft) }
        }
    }

    /** Changes a message that the author has sent. */
    fun change(id: Int, text: String, draft: String?) {
        val token = author.value?.accessToken ?: return
        send(api()!!.privateMessageEdit(PrivateMessageUpdateDTO(id, token, text)), PrivateMessage::readAnswer) { conclude(it, draft) }
    }

    private fun conclude(message: PrivateMessage, draft: String?) {
        MessageActions.renew(message)
        conclude(message.text, draft)
    }
}
