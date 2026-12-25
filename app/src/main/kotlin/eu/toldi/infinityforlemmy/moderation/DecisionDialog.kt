package eu.toldi.infinityforlemmy.moderation

import android.widget.TextView
import androidx.core.util.Consumer
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.databinding.DialogDecisionBinding

/** Asks a moderator whether they are sure, and for what else belongs to their decision. */
object DecisionDialog {
    private const val PREVIEW_LENGTH = 300

    /** Asks for what an action needs. What a tap can undo and nobody has to explain is decided at once. */
    @JvmStatic
    fun ask(activity: BaseActivity, content: ModeratedContent, action: ModeratorAction, onDecided: Consumer<Decision>) {
        val isDone = action in content.done
        val title = activity.getString(action.getTitle(isDone))
        val author = content.author.qualifiedName
        val preview = content.text.take(PREVIEW_LENGTH)
        when (action) {
            ModeratorAction.LOCK, ModeratorAction.PIN, ModeratorAction.PIN_ON_INSTANCE, ModeratorAction.DISTINGUISH ->
                onDecided.accept(Decision())
            ModeratorAction.REMOVE -> show(activity, title, preview, true, false, onDecided)
            ModeratorAction.BAN ->
                show(activity, title, activity.getString(R.string.mod_ban_subject, author, content.community), true, !isDone, onDecided)
            ModeratorAction.BAN_FROM_INSTANCE -> show(activity, title,
                activity.getString(if (isDone) R.string.admin_unban_person_message else R.string.admin_ban_subject, author), true, !isDone, onDecided)
            ModeratorAction.APPOINT -> show(activity, title,
                activity.getString(if (isDone) R.string.community_editor_remove_moderator_message else R.string.mod_appoint_message,
                    author, content.community),
                false, false, onDecided)
            ModeratorAction.PURGE -> show(activity, title, activity.getString(R.string.admin_purge_warning, preview), true, false, onDecided)
        }
    }

    /**
     * @param hasReason whether others can read in the log why it was done
     * @param isBan whether it can end by itself, and can take with it what the person has written
     */
    fun show(activity: BaseActivity, title: String, message: String, hasReason: Boolean, isBan: Boolean, onDecided: Consumer<Decision>) {
        val form = DialogDecisionBinding.inflate(activity.layoutInflater)
        for (view in listOf<TextView>(form.reason, form.days, form.isWithContent)) {
            view.setTextColor(activity.customThemeWrapper.primaryTextColor)
            view.setHintTextColor(activity.customThemeWrapper.secondaryTextColor)
            activity.typeface?.let(view::setTypeface)
        }
        form.reason.isVisible = hasReason
        form.days.isVisible = isBan
        form.isWithContent.isVisible = isBan
        MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(title)
            .setMessage(message)
            .setView(form.root)
            .setPositiveButton(R.string.ok) { _, _ ->
                onDecided.accept(Decision(form.reason.text.toString(), form.days.text.toString().toIntOrNull(), form.isWithContent.isChecked))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
