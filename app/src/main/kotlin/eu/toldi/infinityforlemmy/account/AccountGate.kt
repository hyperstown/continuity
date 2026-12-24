package eu.toldi.infinityforlemmy.account

import android.app.Application
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.asynctasks.SwitchAccount
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent
import eu.toldi.infinityforlemmy.inbox.InboxCount
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import javax.inject.Inject
import javax.inject.Named

/** Changes to the account that a screen was opened for: a notification can be for another one than the current. */
class AccountGate(application: Application) : AndroidViewModel(application) {
    companion object {
        /** The full name of the account that a screen is for. Without it, that is the current one. */
        const val EXTRA_ACCOUNT_NAME = "ENAN"

        @JvmStatic
        fun of(activity: BaseActivity): AccountGate = ViewModelProvider(activity)[AccountGate::class.java]
    }

    @Inject @field:Named("no_oauth") lateinit var retrofit: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var inboxCount: InboxCount

    private var isChanging = false
    /** Whether the change worked, as soon as that is known. */
    private val hasChanged = MutableLiveData<Boolean>()

    init {
        (application as Infinity).appComponent.inject(this)
    }

    /**
     * Has to be called each time the activity is made. It is closed if the account does not exist any more.
     *
     * @param onReady is called once the account is the current one, which is right now in most cases
     */
    fun pass(activity: BaseActivity, onReady: Runnable) {
        val name = activity.intent.getStringExtra(EXTRA_ACCOUNT_NAME)
        if (name == null || name == currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)) {
            onReady.run()
            return
        }
        hasChanged.observe(activity) { isReady -> if (isReady) onReady.run() else activity.finish() }
        if (!isChanging) {
            isChanging = true
            changeTo(name)
        }
    }

    private fun changeTo(name: String) =
        SwitchAccount.switchAccount(database, retrofit, currentAccount, Handler(Looper.getMainLooper()), name) { account ->
            if (account != null) {
                EventBus.getDefault().post(SwitchAccountEvent(this))
                inboxCount.renew()
            }
            Toast.makeText(getApplication(), if (account == null) R.string.notification_account_removed else R.string.account_switched,
                Toast.LENGTH_SHORT).show()
            hasChanged.value = account != null
        }
}
