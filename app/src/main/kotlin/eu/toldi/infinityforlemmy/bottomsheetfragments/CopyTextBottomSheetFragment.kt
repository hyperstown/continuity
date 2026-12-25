package eu.toldi.infinityforlemmy.bottomsheetfragments

import androidx.core.os.bundleOf
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.databinding.CopyTextMaterialDialogBinding
import eu.toldi.infinityforlemmy.markdown.LemmyMarkdown

/** Copies a text, or shows it so that the user can copy a part of it. */
class CopyTextBottomSheetFragment : OptionsBottomSheetFragment() {
    companion object {
        private const val MARKDOWN = "markdown"

        @JvmStatic
        fun show(activity: BaseActivity, markdown: String) {
            val sheet = CopyTextBottomSheetFragment()
            sheet.arguments = bundleOf(MARKDOWN to markdown)
            sheet.show(activity.supportFragmentManager, null)
        }
    }

    override fun addOptions() {
        val activity = requireActivity() as BaseActivity
        val markdown = requireArguments().getString(MARKDOWN)!!
        // Nothing is left of a text that only has a picture without a description.
        val text = LemmyMarkdown.toPlainText(markdown).ifEmpty { markdown }
        val hasMarkdown = text != markdown.trim()
        addOption(0, R.string.copy_raw_text) { showWhole(activity, text) }
        if (hasMarkdown) {
            addOption(0, R.string.copy_markdown) { showWhole(activity, markdown) }
        }
        addOption(0, R.string.copy_all_raw_text) { activity.copyText(text) }
        if (hasMarkdown) {
            addOption(0, R.string.copy_all_markdown) { activity.copyText(markdown) }
        }
    }

    private fun showWhole(activity: BaseActivity, text: String) {
        val views = CopyTextMaterialDialogBinding.inflate(activity.layoutInflater)
        views.textViewCopyTextMaterialDialog.text = text
        MaterialAlertDialogBuilder(activity, R.style.CopyTextMaterialAlertDialogTheme)
            .setTitle(R.string.copy_text)
            .setView(views.root)
            .setPositiveButton(R.string.copy_all) { _, _ -> activity.copyText(text) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
