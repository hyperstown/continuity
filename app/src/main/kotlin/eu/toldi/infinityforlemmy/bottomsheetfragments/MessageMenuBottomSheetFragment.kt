package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import androidx.fragment.app.FragmentManager
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.ViewUserDetailActivity
import eu.toldi.infinityforlemmy.inbox.MessageActions
import eu.toldi.infinityforlemmy.inbox.PrivateMessage

/** Everything that the user can do with a private message. */
class MessageMenuBottomSheetFragment : OptionsBottomSheetFragment() {
    /** The fragment or activity that shows the message. */
    interface Host {
        val messageActions: MessageActions

        /** The message as it is now, or null if the screen does not have it. */
        fun findMessage(id: Int): PrivateMessage?

        /** Whether the user can mark the message as read, or else as unread. Null where neither makes sense. */
        fun isUnread(message: PrivateMessage): Boolean? = null

        fun setRead(message: PrivateMessage, isRead: Boolean) = Unit
    }

    companion object {
        private const val MESSAGE = "message"

        /** @param manager of the fragments in a [Host] */
        fun show(manager: FragmentManager, message: PrivateMessage) {
            MessageMenuBottomSheetFragment().apply {
                arguments = Bundle().apply { putInt(MESSAGE, message.id) }
            }.show(manager, null)
        }
    }

    override fun addOptions() {
        val host = (parentFragment ?: requireActivity()) as Host
        val message = host.findMessage(requireArguments().getInt(MESSAGE))
        if (message == null) {
            // Android has ended the app in the meantime, and the messages are not there yet.
            dismissAllowingStateLoss()
            return
        }
        val actions = host.messageActions
        val isOwn = actions.isOwn(message)
        val peer = actions.getPeer(message)

        host.isUnread(message)?.let { isUnread ->
            addOption(R.drawable.ic_check_circle_toolbar_24dp, if (isUnread) R.string.action_mark_read else R.string.action_mark_unread) {
                host.setRead(message, isUnread)
            }
        }
        if (isOwn && message.isDeleted) {
            addOption(R.drawable.ic_undo_24dp, R.string.restore) { actions.restore(message) }
        } else if (isOwn) {
            addOption(R.drawable.ic_edit_24dp, R.string.edit) { actions.edit(message) }
            addOption(R.drawable.ic_delete_24dp, R.string.delete) { actions.delete(message) }
        }
        addOption(R.drawable.ic_copy_24dp, R.string.copy_text) { actions.copyText(message) }
        addOption(R.drawable.ic_account_circle_24dp, peer.qualifiedName) {
            startActivity(ViewUserDetailActivity.intent(requireContext(), peer.qualifiedName))
        }
        if (!isOwn) {
            addOption(R.drawable.ic_report_24dp, R.string.report_message) { actions.report(message) }
        }
        if (peer.id != message.author.id || !isOwn) {
            addOption(R.drawable.ic_block_24dp, R.string.block_user) { actions.block(peer) }
        }
    }
}
