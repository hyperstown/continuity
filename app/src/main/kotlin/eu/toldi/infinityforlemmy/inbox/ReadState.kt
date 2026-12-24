package eu.toldi.infinityforlemmy.inbox

import android.content.Context
import android.content.SharedPreferences
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.ChangeReport
import eu.toldi.infinityforlemmy.apis.Changes
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.dto.AuthDTO
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import javax.inject.Inject
import javax.inject.Named

/** Whether something in the inbox is read. Every screen is told when this changes. */
data class ReadState(val kind: InboxKind, val id: Int, val isRead: Boolean)

/** Marks what is in the inbox as read or unread, as the account that is signed in. */
class ReadMarker(context: Context) {
    companion object {
        // Shared by all screens, so that everything that happens to a thing stays in order.
        private val changes = InboxKind.values().associateWith {
            Changes(object : Changes.Kind<ReadState> {
                override fun idOf(state: ReadState) = state.id

                override fun show(state: ReadState) = EventBus.getDefault().post(state)
            })
        }
    }

    @Inject @field:Named("no_oauth") lateinit var retrofit: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var count: InboxCount

    private val app = context.applicationContext
    private val notifications = InboxNotifications(app)

    private val account: String?

    init {
        (app as Infinity).appComponent.inject(this)
        account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
    }

    /** @param isQuiet whether the user does not have to know if it fails, because the app will try again */
    fun mark(kind: InboxKind, id: Int, isRead: Boolean, isQuiet: Boolean = false) {
        val token = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null) ?: return
        cancelNotification(ReadState(kind, id, isRead))
        val call = kind.mark(retrofit.retrofit.create(LemmyAPI::class.java), id, isRead, token)
        changes.getValue(kind).make(ReadState(kind, id, !isRead), { it.copy(isRead = isRead) },
            { listener -> ApiCall.start(call, { null }, listener) },
            object : ChangeReport<ReadState>(app, 0, R.string.message_read_failed) {
                override fun onSuccess(answer: ReadState?) = count.renew()

                override fun onFailure(failure: LoadFailure) {
                    if (!isQuiet) {
                        super.onFailure(failure)
                    }
                }
            })
    }

    /** Tells every screen what the instance has done by itself. */
    fun show(state: ReadState) {
        changes.getValue(state.kind).renew(state)
        cancelNotification(state)
        count.renew()
    }

    private fun cancelNotification(state: ReadState) {
        if (state.isRead) {
            account?.let { notifications.cancel(it, state.kind, state.id) }
        }
    }

    /** Marks everything as read. */
    fun markAll(onDone: () -> Unit) {
        val token = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null) ?: return
        val call = retrofit.retrofit.create(LemmyAPI::class.java).userMarkAllAsRead(AuthDTO(token))
        ApiCall.start(call, { it }, object : ChangeReport<String>(app, R.string.read_all_messages_success, R.string.message_read_failed) {
            override fun onSuccess(answer: String?) {
                super.onSuccess(answer)
                account?.let(notifications::cancelAll)
                count.renew()
                onDone()
            }
        })
    }
}
