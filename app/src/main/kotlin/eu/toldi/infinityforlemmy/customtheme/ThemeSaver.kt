package eu.toldi.infinityforlemmy.customtheme

import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.databinding.DialogThemeNameBinding
import eu.toldi.infinityforlemmy.utils.Utils

/** Saves themes for a screen, and asks for another name if a different theme has it already. */
class ThemeSaver(private val activity: BaseActivity, private val themes: Themes) {
    /**
     * @param replaced the name of the theme that this one takes the place of, if any
     * @param onSaved is not called if the user gives up
     */
    fun save(theme: CustomTheme, replaced: String?, overwrites: Boolean = false, onSaved: () -> Unit = {}) {
        themes.save(theme, replaced, overwrites) { isSaved ->
            if (isSaved) {
                onSaved()
            } else if (!activity.isFinishing && !activity.isDestroyed) {
                askForName(theme.name, onReplace = { save(theme, replaced, true, onSaved) }) { name ->
                    save(theme.copy().also { it.name = name }, replaced, false, onSaved)
                }
            }
        }
    }

    /**
     * @param onReplace to be called if the user wants the theme instead of the other one with its name, null if there is none
     * @param onChosen gets the name that the user wants
     */
    fun askForName(name: String, onReplace: (() -> Unit)? = null, onChosen: (String) -> Unit) {
        val layout = DialogThemeNameBinding.inflate(activity.layoutInflater).root
        val field = layout.editText!!
        val builder = MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(if (onReplace == null) R.string.edit_theme_name else R.string.duplicate_theme_name_dialog_title)
            .setView(layout)
            .setPositiveButton(R.string.ok) { _, _ -> onChosen(field.text.toString().trim()) }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener { Utils.hideKeyboard(activity) }
        if (onReplace != null) {
            builder.setNeutralButton(R.string.override) { _, _ -> onReplace() }
        }
        val confirm = builder.show().getButton(AlertDialog.BUTTON_POSITIVE)
        field.doAfterTextChanged {
            confirm.isEnabled = !it.isNullOrBlank()
            layout.error = null
        }
        field.setText(name)
        field.setSelection(name.length)
        if (onReplace != null) {
            layout.error = activity.getString(R.string.theme_name_taken)
            confirm.isEnabled = false
        }
        field.requestFocus()
        Utils.showKeyboard(activity, Handler(Looper.getMainLooper()), field)
    }
}
