package eu.toldi.infinityforlemmy.privatemessage

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

class SendMessageViewModel : ViewModel() {
    enum class State { READY, SENDING, RECIPIENT_ERROR, SEND_ERROR, SENT }
    val state = MutableLiveData(State.READY)
    var sent: PrivateMessage? = null
        private set

    fun submit(api: LemmyPrivateMessageAPI, peerId: Int?, handle: String, text: String) {
        if (state.value == State.SENDING || text.isBlank()) return
        state.value = State.SENDING
        if (peerId != null) {
            send(api, peerId, text)
        } else {
            api.resolveRecipient(handle, object : LemmyPrivateMessageAPI.Result<Int> {
                override fun success(value: Int) = send(api, value, text)
                override fun failure() { state.value = State.RECIPIENT_ERROR }
            })
        }
    }

    private fun send(api: LemmyPrivateMessageAPI, peerId: Int, text: String) {
        api.send(peerId, text, object : LemmyPrivateMessageAPI.Result<PrivateMessage> {
            override fun success(value: PrivateMessage) {
                sent = value
                state.value = State.SENT
            }
            override fun failure() { state.value = State.SEND_ERROR }
        })
    }

    fun acknowledge() {
        sent = null
        state.value = State.READY
    }
}
