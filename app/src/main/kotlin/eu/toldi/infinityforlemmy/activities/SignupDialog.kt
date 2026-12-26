package eu.toldi.infinityforlemmy.activities

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.isPasswordLengthAllowed
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.databinding.DialogSignupBinding
import eu.toldi.infinityforlemmy.markdown.RowMarkdown
import eu.toldi.infinityforlemmy.utils.FieldErrors
import eu.toldi.infinityforlemmy.utils.Utils
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class SignupDialog : DialogFragment() {
    private var audioPlayer: MediaPlayer? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        DialogSignupBinding.inflate(inflater, container, false).root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val fields = DialogSignupBinding.bind(view)
        val origin = requireArguments().getString("origin")!!
        val model = ViewModelProvider(this)[SignupModel::class.java]
        val activity = requireActivity() as LoginActivity
        val api = activity.registrationApi(origin)
        val rules = RowMarkdown(activity, Glide.with(this), activity.customThemeWrapper.primaryTextColor, false)
        applyTheme(activity, fields)
        fields.signupInstance.text = origin.toHttpUrl().host
        fields.signupWebsite.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(origin + "signup")))
            } catch (_: ActivityNotFoundException) {
                fields.signupStatus.setText(R.string.no_app)
            }
        }
        model.screen.observe(viewLifecycleOwner) { screen ->
            isCancelable = screen != SignupModel.Screen.SUBMITTING
            val form = screen == SignupModel.Screen.FORM || screen == SignupModel.Screen.SUBMITTING
            rules.show(fields.signupRules, listOfNotNull(model.legal, model.question).joinToString("\n\n"), false)
            fields.signupEmail.setHint(if (model.requiresEmail) R.string.registration_email else R.string.registration_email_optional)
            fields.signupAnswer.visibility = if (model.requiresAnswer) View.VISIBLE else View.GONE
            fields.signupCaptcha.visibility = if (model.captcha != null) View.VISIBLE else View.GONE
            fields.signupImage.visibility = fields.signupCaptcha.visibility
            val wav = model.captcha?.optString("wav").orEmpty()
            fields.signupAudio.visibility = if (wav.isNotBlank()) View.VISIBLE else View.GONE
            fields.signupAudio.isEnabled = screen == SignupModel.Screen.FORM
            fields.signupAudio.setOnClickListener {
                playChallenge(wav) { fields.signupStatus.setText(R.string.registration_audio_failed) }
            }
            if (screen != SignupModel.Screen.FORM) releaseAudio()
            model.captcha?.let { captcha ->
                val data = runCatching { Base64.decode(captcha.getString("png"), Base64.DEFAULT) }.getOrNull()
                Glide.with(this).load(data).into(fields.signupImage)
            }
            fields.signupSubmit.isEnabled = screen == SignupModel.Screen.FORM || screen == SignupModel.Screen.ERROR
            fields.signupSubmit.setText(if (screen == SignupModel.Screen.ERROR) R.string.retry else R.string.register_on_instance)
            listOf(fields.signupUsername, fields.signupEmail, fields.signupPassword, fields.signupConfirm,
                fields.signupAnswer, fields.signupCaptcha).forEach { it.isEnabled = form && isCancelable }
            val status = when (screen) {
                SignupModel.Screen.CLOSED -> getString(R.string.registration_closed)
                SignupModel.Screen.ERROR -> getString(R.string.cannot_fetch_user_info)
                else -> model.formError.orEmpty()
            }
            fields.signupStatus.text = status
            fields.signupSubmit.setOnClickListener {
                if (screen == SignupModel.Screen.ERROR) {
                    model.load(api)
                    return@setOnClickListener
                }
                val formData = mutableMapOf<String, Any>()
                fun field(input: EditText, key: String, required: Boolean, trim: Boolean = true): Boolean {
                    val raw = input.text.toString()
                    val value = if (trim) raw.trim() else raw
                    if (value.isEmpty() && required) {
                        FieldErrors.show(input, R.string.registration_required)
                        return false
                    }
                    if (value.isNotEmpty()) formData[key] = value
                    return true
                }
                if (!field(fields.signupUsername, "username", true) ||
                    !field(fields.signupEmail, "email", model.requiresEmail) ||
                    !field(fields.signupPassword, "password", true, false)) return@setOnClickListener
                if (!isPasswordLengthAllowed(fields.signupPassword.text)) {
                    FieldErrors.show(fields.signupPassword, R.string.account_settings_password_length)
                    return@setOnClickListener
                }
                if (fields.signupConfirm.text.toString() != formData["password"]) {
                    FieldErrors.show(fields.signupConfirm, R.string.registration_mismatch)
                    return@setOnClickListener
                }
                formData["password_verify"] = fields.signupConfirm.text.toString()
                formData["show_nsfw"] = false
                if (model.requiresAnswer && !field(fields.signupAnswer, "answer", true)) return@setOnClickListener
                model.captcha?.let {
                    formData["captcha_uuid"] = it.getString("uuid")
                    if (!field(fields.signupCaptcha, "captcha_answer", true)) return@setOnClickListener
                    fields.signupCaptcha.text.clear()
                }
                model.register(api, formData, getString(R.string.registration_failed))
            }
            if (screen == SignupModel.Screen.DONE) {
                val response = model.response ?: return@observe
                val result = Bundle().apply {
                    putString("origin", origin)
                    putString("username", model.username)
                    if (!response.isNull("jwt")) putString("jwt", response.getString("jwt"))
                    val messages = mutableListOf<String>()
                    if (response.optBoolean("verify_email_sent")) messages.add(getString(R.string.registration_pending_email))
                    if (response.optBoolean("registration_created")) messages.add(getString(R.string.registration_pending_review))
                    putString("message", messages.joinToString("\n").ifEmpty { getString(R.string.registration_complete) })
                }
                parentFragmentManager.setFragmentResult("registration", result)
                dismiss()
            }
        }
        if (model.screen.value == null) model.load(api)
    }

    /** The form looks like the other dialogs of the app. */
    private fun applyTheme(activity: LoginActivity, fields: DialogSignupBinding) {
        val theme = activity.customThemeWrapper
        activity.applyFormTheme(fields.root)
        activity.applyButtonTheme(fields.signupSubmit)
        listOf(fields.signupAudio, fields.signupWebsite).forEach { it.setTextColor(theme.colorAccent) }
        val card = GradientDrawable().apply {
            setColor(theme.cardViewBackgroundColor)
            cornerRadius = Utils.convertDpToPixel(28f, activity)
        }
        requireDialog().window!!.setBackgroundDrawable(InsetDrawable(card, Utils.convertDpToPixel(16f, activity).toInt()))
    }

    private fun playChallenge(wav: String, onError: () -> Unit) {
        releaseAudio()
        try {
            // A challenge is a short clip. Bound the allocation on low-memory devices.
            require(wav.length <= 4 * 1024 * 1024)
            val bytes = Base64.decode(wav, Base64.DEFAULT)
            require(bytes.isNotEmpty())
            val player = MediaPlayer()
            audioPlayer = player
            player.setOnPreparedListener { if (audioPlayer === it) it.start() }
            player.setOnCompletionListener { if (audioPlayer === it) releaseAudio() }
            player.setOnErrorListener { failed, _, _ ->
                if (audioPlayer === failed) {
                    releaseAudio()
                    onError()
                }
                true
            }
            player.setDataSource(object : MediaDataSource() {
                override fun getSize() = bytes.size.toLong()
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    if (size == 0) return 0
                    if (position < 0 || position >= bytes.size) return -1
                    val start = position.toInt()
                    val count = minOf(size, bytes.size - start)
                    bytes.copyInto(buffer, offset, start, start + count)
                    return count
                }
                override fun close() = Unit
            })
            player.prepareAsync()
        } catch (_: Exception) {
            releaseAudio()
            onError()
        }
    }

    private fun releaseAudio() {
        val player = audioPlayer
        audioPlayer = null
        player?.release()
    }

    override fun onStop() {
        releaseAudio()
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    companion object {
        @JvmStatic fun forInstance(origin: String) = SignupDialog().apply { arguments = Bundle().apply { putString("origin", origin) } }
    }
}

class SignupModel : ViewModel() {
    enum class Screen { LOADING, FORM, CLOSED, SUBMITTING, ERROR, DONE }
    val screen = MutableLiveData<Screen>()
    private var site: JSONObject? = null
    var captcha: JSONObject? = null
        private set
    var username: String? = null
        private set
    var response: JSONObject? = null
        private set
    var formError: String? = null
        private set
    val requiresEmail get() = site?.optBoolean("require_email_verification") != false
    val requiresAnswer get() = site?.optString("registration_mode").equals("RequireApplication", true)
    val question get() = site?.takeUnless { it.isNull("application_question") }?.getString("application_question")
    val legal get() = site?.takeUnless { it.isNull("legal_information") }?.getString("legal_information")
    private var call: Call<String>? = null

    fun load(api: LemmyAPI) {
        screen.value = Screen.LOADING
        request(api.getSiteInfo(null), { screen.value = Screen.ERROR }) { json ->
            site = json.getJSONObject("site_view").getJSONObject("local_site")
            when {
                site!!.optString("registration_mode").equals("Closed", true) -> screen.value = Screen.CLOSED
                site!!.optBoolean("captcha_enabled") -> loadCaptcha(api)
                else -> screen.value = Screen.FORM
            }
        }
    }

    private fun loadCaptcha(api: LemmyAPI) {
        screen.value = Screen.LOADING
        request(api.captcha, { screen.value = Screen.ERROR }) {
            captcha = it.getJSONObject("ok")
            screen.value = Screen.FORM
        }
    }

    fun register(api: LemmyAPI, fields: Map<String, Any>, fallback: String) {
        if (screen.value != Screen.FORM) return
        username = fields["username"] as String
        screen.value = Screen.SUBMITTING
        request(api.register(fields), { reason ->
            formError = reason?.replace('_', ' ') ?: fallback
            if (captcha != null) loadCaptcha(api) else screen.value = Screen.FORM
        }) { json ->
            require(!json.isNull("jwt") || json.has("registration_created") || json.has("verify_email_sent"))
            response = json
            screen.value = Screen.DONE
        }
    }

    private fun request(next: Call<String>, failure: (String?) -> Unit, success: (JSONObject) -> Unit) {
        call = next
        next.enqueue(object : Callback<String> {
            override fun onResponse(call: Call<String>, response: Response<String>) {
                if (call.isCanceled) return
                if (!response.isSuccessful) {
                    val reason = runCatching { response.errorBody()?.use { JSONObject(it.string()).getString("error") } }.getOrNull()
                    failure(reason)
                    return
                }
                runCatching { success(JSONObject(response.body() ?: "")) }.onFailure { failure(null) }
            }
            override fun onFailure(call: Call<String>, error: Throwable) {
                if (!call.isCanceled) failure(null)
            }
        })
    }

    override fun onCleared() { call?.cancel() }
}
