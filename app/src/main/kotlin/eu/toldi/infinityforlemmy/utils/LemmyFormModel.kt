package eu.toldi.infinityforlemmy.utils

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import eu.toldi.infinityforlemmy.R
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/** State and request handling shared by screens that edit data on a Lemmy instance. */
open class LemmyFormModel : ViewModel() {
    enum class State { LOADING, READY, BUSY, ERROR }

    /** A message for the user: a string resource, or an instance error code with its HTTP status. */
    data class Message(val text: Int = 0, val detail: String? = null, val status: Int = 0)

    val state = MutableLiveData(State.LOADING)
    val message = MutableLiveData<Message?>()
    protected val main = Handler(Looper.getMainLooper())

    /** Moves from READY to BUSY. Returns false while another request is running. */
    protected fun ready(): Boolean {
        if (state.value != State.READY) return false
        state.value = State.BUSY
        return true
    }

    protected fun callback(failed: () -> Unit = { state.value = State.READY }, success: (String) -> Unit) =
        object : Callback<String> {
            override fun onResponse(call: Call<String>, response: Response<String>) {
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    runCatching { success(body) }.onFailure {
                        message.value = Message(detail = it.message)
                        failed()
                    }
                } else {
                    message.value = Message(detail = errorCode(response.errorBody()?.use { it.string() }),
                        status = response.code())
                    failed()
                }
            }

            override fun onFailure(call: Call<String>, t: Throwable) {
                message.value = Message(detail = t.localizedMessage)
                failed()
            }
        }

    companion object {
        /** The error code in a Lemmy error body, such as "incorrect_login". */
        @JvmStatic
        fun errorCode(body: String?): String? =
            body?.let { runCatching { JSONObject(it).optString("error") }.getOrNull() }?.takeIf(String::isNotBlank)

        private val ERRORS = mapOf(
            "incorrect_login" to R.string.account_settings_wrong_password,
            "not_logged_in" to R.string.sign_in_again,
            "incorrect_totp_token" to R.string.account_settings_wrong_code,
            "email_already_exists" to R.string.account_settings_email_taken,
            "email_required" to R.string.account_settings_email_required,
            "invalid_display_name" to R.string.account_settings_invalid_display_name,
            "invalid_matrix_id" to R.string.account_settings_invalid_matrix,
            "bio_length_overflow" to R.string.account_settings_bio_too_long,
            "rate_limit_error" to R.string.account_settings_rate_limited,
            "community_already_exists" to R.string.community_editor_name_taken,
            "invalid_name" to R.string.community_editor_name_hint,
            "only_admins_can_create_communities" to R.string.community_editor_admins_only,
            "not_a_moderator" to R.string.community_editor_not_moderator,
            "not_top_mod" to R.string.community_editor_not_top_mod,
            "couldnt_find_person" to R.string.community_editor_person_not_found,
            "couldnt_find_object" to R.string.community_editor_person_not_found,
            "banned_from_community" to R.string.community_editor_banned,
            "cant_block_admin" to R.string.cannot_block_admin,
            "cant_block_local_instance" to R.string.cannot_block_own_instance,
        )

        /** Text for [message] in the user's language. */
        @JvmStatic
        fun describe(context: Context, message: Message): String = when {
            message.text != 0 -> context.getString(message.text)
            message.status == 0 -> message.detail ?: context.getString(R.string.account_settings_failed)
            else -> ERRORS[message.detail]?.let(context::getString)
                ?: context.getString(R.string.account_settings_rejected, message.detail ?: "HTTP ${message.status}")
        }
    }
}
