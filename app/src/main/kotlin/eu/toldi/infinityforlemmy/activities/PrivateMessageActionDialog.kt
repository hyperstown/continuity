package eu.toldi.infinityforlemmy.activities

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.databinding.DialogPrivateMessageReportBinding
import eu.toldi.infinityforlemmy.privatemessage.LemmyPrivateMessageAPI
import retrofit2.Call

class PrivateMessageActionDialog : DialogFragment() {
    private val host get() = requireActivity() as ViewPrivateMessagesActivity
    private val model get() = ViewModelProvider(this)[MessageActionModel::class.java]

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val fields = DialogPrivateMessageReportBinding.inflate(host.layoutInflater)
        val messageId = requireArguments().getInt("message_id")
        val peerId = host.intent.getIntExtra(ViewPrivateMessagesActivity.EXTRA_PEER_ID, 0)
        val peer = host.intent.getStringExtra(ViewPrivateMessagesActivity.EXTRA_PEER_NAME)
        val report = messageId > 0
        fields.alsoBlock.text = getString(R.string.pm_also_block, peer)
        if (!report) {
            fields.reportReason.visibility = View.GONE
            fields.alsoBlock.visibility = View.GONE
        }
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (report) R.string.pm_report else R.string.block_user)
            .setMessage(if (report) getString(R.string.pm_report_explanation) else getString(R.string.pm_block_person, peer))
            .setView(fields.root)
            .setPositiveButton(if (report) R.string.send_report else R.string.block_user, null)
            .setNegativeButton(android.R.string.cancel, null)
        return builder.create().apply {
            setOnShowListener {
                val submit = getButton(AlertDialog.BUTTON_POSITIVE)
                val cancel = getButton(AlertDialog.BUTTON_NEGATIVE)
                submit.setOnClickListener {
                    if (!host.ownsConversation()) {
                        dismiss()
                        return@setOnClickListener
                    }
                    val reason = fields.reportReason.text.toString().trim()
                    if (report && reason.isEmpty() && !model.reportSent) {
                        fields.reportReason.error = getString(R.string.pm_report_reason)
                        return@setOnClickListener
                    }
                    model.submit(host.api, messageId, peerId, reason, !report || fields.alsoBlock.isChecked)
                }
                model.state.observe(this@PrivateMessageActionDialog) { state ->
                    val busy = state == MessageActionModel.State.BUSY
                    this@PrivateMessageActionDialog.isCancelable = !busy
                    cancel.isEnabled = !busy
                    submit.isEnabled = !busy
                    fields.reportReason.isEnabled = !busy && !model.reportSent
                    fields.alsoBlock.isEnabled = !busy && !model.reportSent
                    if (model.reportSent) submit.setText(R.string.block_user)
                    fields.reportStatus.text = when (state) {
                        MessageActionModel.State.REPORT_ERROR -> getString(R.string.report_failed)
                        MessageActionModel.State.BLOCK_ERROR -> getString(if (model.reportSent) R.string.pm_partial_failure else R.string.block_user_failed)
                        else -> ""
                    }
                    if (state == MessageActionModel.State.REPORTED || state == MessageActionModel.State.BLOCKED) {
                        Toast.makeText(requireContext(), if (state == MessageActionModel.State.BLOCKED)
                            R.string.block_user_success else R.string.report_successful, Toast.LENGTH_SHORT).show()
                        this@PrivateMessageActionDialog.dismiss()
                        if (state == MessageActionModel.State.BLOCKED) host.finish()
                    }
                }
            }
        }
    }

    companion object {
        @JvmStatic fun newInstance(messageId: Int) = PrivateMessageActionDialog().apply {
            arguments = Bundle().apply { putInt("message_id", messageId) }
        }
    }
}

class MessageActionModel(private val saved: SavedStateHandle) : ViewModel() {
    enum class State { READY, BUSY, REPORTED, BLOCKED, REPORT_ERROR, BLOCK_ERROR }
    val reportSent get() = saved.get<Boolean>("reported") == true
    val state = MutableLiveData(if (reportSent) State.BLOCK_ERROR else State.READY)
    private var request: Call<String>? = null

    fun submit(api: LemmyPrivateMessageAPI, messageId: Int, peerId: Int, reason: String, alsoBlock: Boolean) {
        if (state.value == State.BUSY || peerId <= 0) return
        state.value = State.BUSY
        if (messageId == 0 || reportSent) {
            block(api, peerId)
            return
        }
        request = api.report(messageId, reason, object : LemmyPrivateMessageAPI.Result<Boolean> {
            override fun success(value: Boolean) {
                if (!value) {
                    failure()
                    return
                }
                saved["reported"] = true
                if (alsoBlock) block(api, peerId) else state.value = State.REPORTED
            }
            override fun failure() { state.value = State.REPORT_ERROR }
        })
    }

    private fun block(api: LemmyPrivateMessageAPI, peerId: Int) {
        request = api.block(peerId, object : LemmyPrivateMessageAPI.Result<Boolean> {
            override fun success(value: Boolean) { state.value = if (value) State.BLOCKED else State.BLOCK_ERROR }
            override fun failure() { state.value = State.BLOCK_ERROR }
        })
    }

    override fun onCleared() { request?.cancel() }
}
