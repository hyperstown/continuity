package eu.toldi.infinityforlemmy.inbox

import android.content.SharedPreferences
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.ComposeMessageActivity
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.ChangeReport
import eu.toldi.infinityforlemmy.apis.Changes
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.blocks.Block
import eu.toldi.infinityforlemmy.blocks.BlockDialog
import eu.toldi.infinityforlemmy.bottomsheetfragments.CopyTextBottomSheetFragment
import eu.toldi.infinityforlemmy.customviews.ReportDialog
import eu.toldi.infinityforlemmy.dto.PrivateMessageDeleteDTO
import eu.toldi.infinityforlemmy.dto.PrivateMessageReportDTO
import eu.toldi.infinityforlemmy.events.PrivateMessageChangedEvent
import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import javax.inject.Inject
import javax.inject.Named

/**
 * What the user can do with a private message, as the account that is signed in. A change shows at once on every screen, see
 * [PrivateMessageChangedEvent], and is taken back if the instance refuses it.
 */
class MessageActions(private val activity: BaseActivity) {
    companion object {
        // Shared by all screens, so that everything that happens to a message stays in order.
        private val changes = Changes(object : Changes.Kind<PrivateMessage> {
            override fun idOf(message: PrivateMessage) = message.id

            override fun show(message: PrivateMessage) = EventBus.getDefault().post(PrivateMessageChangedEvent(message))
        })

        /** Tells every screen what the instance has just sent about a message. */
        fun renew(message: PrivateMessage) = changes.renew(message)
    }

    @Inject @field:Named("no_oauth") lateinit var retrofit: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var database: RedditDataRoomDatabase

    private val account: String?
    private val accessToken: String?

    init {
        (activity.application as Infinity).appComponent.inject(this)
        account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        accessToken = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
    }

    private val api get() = retrofit.retrofit.create(LemmyAPI::class.java)

    /** Whether the user wrote the message. */
    fun isOwn(message: PrivateMessage) = message.isBy(account)

    /** Whom the user has exchanged the message with. */
    fun getPeer(message: PrivateMessage) = message.peerOf(account)

    fun edit(message: PrivateMessage) = activity.startActivity(ComposeMessageActivity.edit(activity, message))

    /** Deletes the message once the user has confirmed it. */
    fun delete(message: PrivateMessage) {
        MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.delete_this_message)
            .setMessage(R.string.are_you_sure)
            .setPositiveButton(R.string.delete) { _, _ -> setDeleted(message, true) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun restore(message: PrivateMessage) = setDeleted(message, false)

    private fun setDeleted(message: PrivateMessage, isDeleted: Boolean) {
        val token = accessToken ?: return
        val call = api.privateMessageDelete(PrivateMessageDeleteDTO(message.id, token, isDeleted))
        changes.make(message, { it.copy(isDeleted = isDeleted) }, { listener -> ApiCall.start(call, PrivateMessage::readAnswer, listener) },
            ChangeReport(activity, 0, if (isDeleted) R.string.message_delete_failed else R.string.message_restore_failed))
    }

    fun copyText(message: PrivateMessage) =
        CopyTextBottomSheetFragment.show(activity.supportFragmentManager, message.text, message.text)

    /** Reports the message to the administrators of the instance. */
    fun report(message: PrivateMessage) {
        val token = accessToken ?: return
        ReportDialog.show(activity, activity.customThemeWrapper, R.string.report_message, R.string.report_message_explanation) { reason ->
            api.privateMessageReport(PrivateMessageReportDTO(message.id, token, reason))
        }
    }

    fun block(person: BasicUserInfo) {
        if (account != null && accessToken != null) {
            BlockDialog.show(activity, database, retrofit.retrofit, accessToken, Block.of(account, person))
        }
    }
}
