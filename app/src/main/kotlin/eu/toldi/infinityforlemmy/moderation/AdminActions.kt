package eu.toldi.infinityforlemmy.moderation

import android.app.Activity
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.utils.LemmyFormModel
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST

/** Lemmy 0.19 endpoints that instance administrators use on people. */
interface AdminAPI {
    @Headers("Content-Type: application/json")
    @POST("api/v3/user/ban")
    fun ban(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/admin/add")
    fun setAdmin(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/admin/purge/person")
    fun purgePerson(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @GET("api/v3/user/banned")
    fun banned(): Call<String>
}

/** Builds the requests behind the administrator menu on a profile. */
object AdminForms {
    @JvmStatic
    fun ban(personId: Int, ban: Boolean, reason: String, removeData: Boolean, days: Int?, now: Long): Map<String, Any> = buildMap {
        put("person_id", personId)
        put("ban", ban)
        put("remove_data", ban && removeData)
        if (reason.isNotBlank()) put("reason", reason.trim())
        if (ban && days != null && days > 0) put("expires", now / 1000 + days * 86_400L)
    }

    @JvmStatic
    fun admin(personId: Int, added: Boolean): Map<String, Any> = mapOf("person_id" to personId, "added" to added)

    @JvmStatic
    fun purge(personId: Int, reason: String): Map<String, Any> = buildMap {
        put("person_id", personId)
        if (reason.isNotBlank()) put("reason", reason.trim())
    }
}

/** The administrator menu for another person's profile. */
object AdminActions {
    fun interface Changed {
        fun changed()
    }

    @JvmStatic
    fun show(activity: Activity, retrofit: Retrofit, personId: Int, name: String, banned: Boolean, admin: Boolean,
             changed: Changed) {
        val api = retrofit.create(AdminAPI::class.java)
        val labels = arrayOf(
            activity.getString(if (banned) R.string.admin_unban_person else R.string.admin_ban_person),
            activity.getString(if (admin) R.string.admin_remove_admin else R.string.admin_appoint_admin),
            activity.getString(R.string.admin_purge_person))
        MaterialAlertDialogBuilder(activity).setTitle(name).setItems(labels) { _, which ->
            when (which) {
                0 -> if (banned) confirm(activity, labels[0], activity.getString(R.string.admin_unban_person_message, name), false) { reason, _, _ ->
                        send(activity, api.ban(AdminForms.ban(personId, false, reason, false, null, System.currentTimeMillis())), changed)
                    }
                    else confirm(activity, labels[0], activity.getString(R.string.admin_ban_subject, name), true) { reason, removeData, days ->
                        send(activity, api.ban(AdminForms.ban(personId, true, reason, removeData, days, System.currentTimeMillis())), changed)
                    }
                1 -> MaterialAlertDialogBuilder(activity).setTitle(labels[1])
                    .setMessage(activity.getString(if (admin) R.string.admin_remove_admin_message else R.string.admin_appoint_admin_message, name))
                    .setPositiveButton(labels[1]) { _, _ -> send(activity, api.setAdmin(AdminForms.admin(personId, !admin)), changed) }
                    .setNegativeButton(android.R.string.cancel, null).show()
                else -> confirm(activity, labels[2], activity.getString(R.string.admin_purge_person_message, name), false) { reason, _, _ ->
                    send(activity, api.purgePerson(AdminForms.purge(personId, reason)), changed)
                }
            }
        }.setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun confirm(activity: Activity, title: String, message: String, banOptions: Boolean,
                        accepted: (reason: String, removeData: Boolean, days: Int?) -> Unit) {
        val padding = (20 * activity.resources.displayMetrics.density).toInt()
        val reason = EditText(activity).apply { setHint(R.string.mod_optional_reason) }
        val days = EditText(activity).apply {
            setHint(R.string.admin_ban_days)
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val removeData = CheckBox(activity).apply { setText(R.string.admin_ban_remove_content) }
        val form = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, 0)
            addView(reason)
            if (banOptions) {
                addView(days)
                addView(removeData)
            }
        }
        MaterialAlertDialogBuilder(activity).setTitle(title).setMessage(message).setView(form)
            .setPositiveButton(title) { _, _ ->
                accepted(reason.text.toString(), removeData.isChecked, days.text.toString().toIntOrNull())
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun send(activity: Activity, call: Call<String>, changed: Changed) {
        call.enqueue(object : Callback<String> {
            override fun onResponse(call: Call<String>, response: Response<String>) {
                if (activity.isFinishing) return
                if (response.isSuccessful) {
                    Toast.makeText(activity, R.string.admin_action_done, Toast.LENGTH_SHORT).show()
                    changed.changed()
                } else {
                    val message = LemmyFormModel.Message(detail = LemmyFormModel.errorCode(response.errorBody()?.use { it.string() }),
                        status = response.code())
                    Toast.makeText(activity, LemmyFormModel.describe(activity, message), Toast.LENGTH_LONG).show()
                }
            }

            override fun onFailure(call: Call<String>, t: Throwable) {
                if (!activity.isFinishing) Toast.makeText(activity, t.localizedMessage, Toast.LENGTH_LONG).show()
            }
        })
    }
}
