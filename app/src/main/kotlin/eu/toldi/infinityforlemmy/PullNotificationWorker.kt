package eu.toldi.infinityforlemmy

import android.content.Context
import android.content.SharedPreferences
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import eu.toldi.infinityforlemmy.account.Account
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.inbox.InboxItem
import eu.toldi.infinityforlemmy.inbox.InboxKind
import eu.toldi.infinityforlemmy.inbox.InboxNotifications
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Named
import org.json.JSONException

/** Looks for new replies, mentions and private messages of all accounts, and tells the user about them. */
class PullNotificationWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    @Inject @field:Named("no_oauth") lateinit var retrofit: RetrofitHolder
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var theme: CustomThemeWrapper

    private val notifications = InboxNotifications(context)

    companion object {
        private const val NAME = "PNWT"

        /**
         * Does this in the background regularly, or stops it.
         *
         * @param interval as the settings store it: 15 or 30 minutes, or a number of hours
         * @param isChanged whether the settings have changed; otherwise this only makes sure that the work is planned
         */
        @JvmStatic
        fun schedule(context: Context, isEnabled: Boolean, interval: String, isChanged: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (!isEnabled) {
                manager.cancelUniqueWork(NAME)
                return
            }
            val time = interval.toLong()
            val unit = if (time == 15L || time == 30L) TimeUnit.MINUTES else TimeUnit.HOURS
            val request = PeriodicWorkRequest.Builder(PullNotificationWorker::class.java, time, unit)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            if (isChanged) {
                request.setInitialDelay(time, unit)
            }
            manager.enqueueUniquePeriodicWork(NAME, if (isChanged) ExistingPeriodicWorkPolicy.REPLACE else ExistingPeriodicWorkPolicy.KEEP,
                request.build())
        }
    }

    init {
        (context.applicationContext as Infinity).appComponent.inject(this)
    }

    override fun doWork(): Result {
        if (!notifications.isAllowed) {
            return Result.success()
        }
        val failed = database.accountDao().allAccounts.count { !it.accessToken.isNullOrEmpty() && !check(it) }
        return if (failed == 0) Result.success() else Result.retry()
    }

    /** @return whether its instance has answered */
    private fun check(account: Account): Boolean {
        val api = retrofit.forAccount(account.instance_url, account.accessToken).create(LemmyAPI::class.java)
        val news = mutableListOf<InboxItem>()
        var isComplete = true
        for (kind in InboxKind.values()) {
            try {
                news += findNews(api, account, kind)
            } catch (e: IOException) {
                isComplete = false
            } catch (e: JSONException) {
                isComplete = false
            }
        }
        if (news.isNotEmpty()) {
            news.sortByDescending { it.time }
            notifications.show(account.accountName, news, theme.colorPrimaryLightTheme)
            val editor = settings.edit()
            for ((kind, items) in news.groupBy { it.kind }) {
                editor.putLong(timeKey(account, kind), items.first().time)
            }
            editor.apply()
        }
        return isComplete
    }

    /** What the account has got since the last time, and not read yet. */
    private fun findNews(api: LemmyAPI, account: Account, kind: InboxKind): List<InboxItem> {
        val response = kind.request(api, 1, true, account.accessToken).execute()
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            if (response.code() == 401 || response.code() == 403) {
                // The account has to sign in again. The app says so as soon as it is open.
                return emptyList()
            }
            throw IOException("HTTP ${response.code()}")
        }
        val page = kind.read(response.body()!!, account.accountName)
        if (!page.hasMore) {
            notifications.keepOnly(account.accountName, kind, page.items.map { it.id }.toSet())
        }
        val latest = settings.getLong(timeKey(account, kind), -1)
        return page.items.filter { !it.isRead && it.time > latest }
    }

    /** Where the time of the newest thing is kept that the user has heard of. */
    private fun timeKey(account: Account, kind: InboxKind): String {
        val key = "${SharedPreferencesUtils.PULL_NOTIFICATION_TIME}:${account.accountName}"
        return if (kind == InboxKind.REPLY) key else "$key:${kind.key}"
    }
}
