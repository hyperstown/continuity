package eu.toldi.infinityforlemmy.moderation

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.ChangeReport
import eu.toldi.infinityforlemmy.user.UserData
import retrofit2.Retrofit

/** What the administrators of an instance can do with a person. */
object AdminActions {
    /** @param onChanged is called when the instance has done what the user has chosen */
    @JvmStatic
    fun show(activity: BaseActivity, retrofit: Retrofit, person: UserData, onChanged: Runnable) {
        val name = person.fullName
        val isBanned = person.isBanned
        val isAdmin = person.isAdmin
        val titles = listOf(
            if (isBanned) R.string.admin_unban_person else R.string.admin_ban_person,
            if (isAdmin) R.string.admin_remove_admin else R.string.admin_appoint_admin,
            R.string.admin_purge_person,
        ).map(activity::getString)

        fun ask(title: String, message: Int, hasReason: Boolean, isBan: Boolean, write: (Decision) -> ModerationRequest) =
            DecisionDialog.show(activity, title, activity.getString(message, name), hasReason, isBan) {
                send(activity, retrofit, write(it), onChanged)
            }
        MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(name)
            .setItems(titles.toTypedArray()) { _, which ->
                when (which) {
                    0 -> ask(titles[0], if (isBanned) R.string.admin_unban_person_message else R.string.admin_ban_subject, true, !isBanned) {
                        PersonRequests.ban(person.id, !isBanned, it, System.currentTimeMillis())
                    }
                    1 -> ask(titles[1], if (isAdmin) R.string.admin_remove_admin_message else R.string.admin_appoint_admin_message, false, false) {
                        PersonRequests.makeAdmin(person.id, !isAdmin)
                    }
                    else -> ask(titles[2], R.string.admin_purge_person_message, true, false) { PersonRequests.purge(person.id, it) }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun send(activity: BaseActivity, retrofit: Retrofit, request: ModerationRequest, onChanged: Runnable) =
        ApiCall.start(retrofit.create(ModerationAPI::class.java).change(request.path, request.form), { it },
            object : ChangeReport<String>(activity, R.string.admin_action_done, R.string.request_failed) {
                override fun onSuccess(answer: String?) {
                    super.onSuccess(answer)
                    onChanged.run()
                }
            })
}
