package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.composer.Drafts
import eu.toldi.infinityforlemmy.composer.MessageComposerModel
import eu.toldi.infinityforlemmy.composer.MessageDraft
import eu.toldi.infinityforlemmy.databinding.ComposerRecipientBinding
import eu.toldi.infinityforlemmy.inbox.PrivateMessage

/** Writes a private message, or changes one. */
class ComposeMessageActivity : ComposerActivity() {
    private lateinit var fields: ComposerRecipientBinding
    private val recipient: String? get() = intent.getStringExtra(EXTRA_RECIPIENT)
    /** The message to change, or 0. */
    private val message get() = intent.getIntExtra(EXTRA_MESSAGE, 0)

    override val model by lazy { ViewModelProvider(this)[MessageComposerModel::class.java] }
    override val draftType get() = if (message == 0) Drafts.MESSAGE else Drafts.EDIT
    override val draftTarget get() = if (message == 0) recipient ?: "new" else "message:$message"
    override val isDraftWanted get() = true
    override val isDraftExpected get() = intent.getBooleanExtra(EXTRA_GOES_ON, false)

    companion object {
        private const val EXTRA_RECIPIENT = "recipient"
        private const val EXTRA_MESSAGE = "message"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_GOES_ON = "goes_on"
        private const val MAX_TEXT = 10_000

        /** @param recipient the full name of a person, or null to have one entered */
        @JvmStatic
        fun create(context: Context, recipient: String?): Intent =
            Intent(context, ComposeMessageActivity::class.java).putExtra(EXTRA_RECIPIENT, recipient)

        /** Goes on with a message for this person, which another screen has just kept as a draft. */
        fun goOn(context: Context, recipient: String): Intent = create(context, recipient).putExtra(EXTRA_GOES_ON, true)

        /** Changes a message that the current account has sent. */
        fun edit(context: Context, message: PrivateMessage): Intent = create(context, message.recipient.qualifiedName)
            .putExtra(EXTRA_MESSAGE, message.id).putExtra(EXTRA_TEXT, message.text)

        /** What keeps this from being a message, or null. */
        @StringRes
        fun findProblem(text: String): Int? = when {
            text.isBlank() -> R.string.message_content_required
            text.codePointCount(0, text.length) > MAX_TEXT -> R.string.comment_text_too_long
            else -> null
        }
    }

    override fun inject() = (application as Infinity).appComponent.inject(this)

    override fun onCreateContent(above: ViewGroup, below: ViewGroup, savedInstanceState: Bundle?) {
        setTitle(if (message == 0) R.string.send_private_message_activity_label else R.string.edit_private_message)
        page.text.setHint(R.string.send_message_content_hint)
        fields = ComposerRecipientBinding.inflate(layoutInflater, below, true)
        recipient?.let {
            fields.recipient.setText(it)
            fields.recipient.isEnabled = false
        }
        // Only its author can change it.
        page.author.isVisible = message == 0
        if (savedInstanceState == null) {
            page.text.setText(intent.getStringExtra(EXTRA_TEXT))
            page.text.setSelection(page.text.length())
        }
        fields.recipient.doAfterTextChanged { typed ->
            // Not when the screen shows a name itself.
            if (fields.recipient.hasFocus()) {
                suggestPeople(typed.toString().trim().removePrefix("@")) { name ->
                    fields.recipient.setText(name)
                    write()
                }
            }
        }
        write(if (recipient == null) fields.recipient else page.text)
    }

    private fun readRecipient() = fields.recipient.text.toString().trim().removePrefix("@")

    override fun readContent() = MessageDraft(readRecipient(), page.text.text.toString()).write()

    override fun showContent(content: String) {
        val draft = MessageDraft.read(content)
        fields.recipient.setText(draft.recipient)
        page.text.setText(draft.text)
        page.text.setSelection(page.text.length())
    }

    override fun isEmpty(content: String) = MessageDraft.read(content).text.isBlank()

    override fun findProblem(): Int? =
        if (fields.recipient.text.isBlank()) R.string.message_username_required else findProblem(page.text.text.toString().trimEnd())

    override fun send(draft: String?) {
        val text = page.text.text.toString().trimEnd()
        if (message == 0) {
            model.send(readRecipient(), text, draft)
        } else {
            model.change(message, text, draft)
        }
    }

    override fun onSent() {
        Toast.makeText(this, if (message == 0) R.string.send_message_success else R.string.edit_success, Toast.LENGTH_SHORT).show()
    }

    override fun applyCustomTheme() {
        super.applyCustomTheme()
        applyTo(fields.recipient)
        fields.recipientDivider.dividerColor = theme.dividerColor
        fields.textDivider.dividerColor = theme.dividerColor
    }
}
