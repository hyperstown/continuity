package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.composer.Drafts
import eu.toldi.infinityforlemmy.composer.MessageComposerModel
import eu.toldi.infinityforlemmy.databinding.ComposerRecipientBinding
import org.json.JSONObject

/** Writes a private message. */
class ComposeMessageActivity : ComposerActivity() {
    private lateinit var fields: ComposerRecipientBinding
    private val recipient: String? get() = intent.getStringExtra(EXTRA_RECIPIENT)

    override val model by lazy { ViewModelProvider(this)[MessageComposerModel::class.java] }
    override val draftType = Drafts.MESSAGE
    override val draftTarget get() = recipient ?: "new"

    companion object {
        private const val EXTRA_RECIPIENT = "recipient"
        private const val TEXT = "text"
        private const val MAX_TEXT = 10_000

        /** @param recipient the full name of a person, or null to have one entered */
        @JvmStatic
        fun create(context: Context, recipient: String?): Intent =
            Intent(context, ComposeMessageActivity::class.java).putExtra(EXTRA_RECIPIENT, recipient)
    }

    override fun inject() = (application as Infinity).appComponent.inject(this)

    override fun onCreateContent(above: ViewGroup, below: ViewGroup, savedInstanceState: Bundle?) {
        setTitle(R.string.send_private_message_activity_label)
        page.text.setHint(R.string.send_message_content_hint)
        fields = ComposerRecipientBinding.inflate(layoutInflater, below, true)
        recipient?.let {
            fields.recipient.setText(it)
            fields.recipient.isEnabled = false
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

    override fun readContent(): String =
        JSONObject().put(EXTRA_RECIPIENT, fields.recipient.text.toString().trim().removePrefix("@")).put(TEXT, page.text.text.toString()).toString()

    override fun showContent(content: String) {
        val message = JSONObject(content)
        fields.recipient.setText(message.optString(EXTRA_RECIPIENT))
        page.text.setText(message.optString(TEXT))
        page.text.setSelection(page.text.length())
    }

    override fun isEmpty(content: String) = JSONObject(content).optString(TEXT).isBlank()

    override fun findProblem(): Int? {
        val text = page.text.text.toString().trimEnd()
        return when {
            fields.recipient.text.isBlank() -> R.string.message_username_required
            text.isBlank() -> R.string.message_content_required
            text.codePointCount(0, text.length) > MAX_TEXT -> R.string.comment_text_too_long
            else -> null
        }
    }

    override fun send(draft: String?) =
        model.send(fields.recipient.text.toString().trim().removePrefix("@"), page.text.text.toString().trimEnd(), draft)

    override fun onSent() {
        Toast.makeText(this, R.string.send_message_success, Toast.LENGTH_SHORT).show()
    }

    override fun applyCustomTheme() {
        super.applyCustomTheme()
        applyTo(fields.recipient)
        fields.recipientDivider.dividerColor = theme.dividerColor
        fields.textDivider.dividerColor = theme.dividerColor
    }
}
