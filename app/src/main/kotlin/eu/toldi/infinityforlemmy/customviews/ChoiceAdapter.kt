package eu.toldi.infinityforlemmy.customviews

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Spinner
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.utils.Utils

/** The rows of a drop-down list, in the colors and the font of the app. */
class ChoiceAdapter private constructor(private val activity: BaseActivity, choices: List<String>) :
    ArrayAdapter<String>(activity, android.R.layout.simple_spinner_dropdown_item, choices) {

    private val background
        get() = GradientDrawable().apply {
            setColor(activity.customThemeWrapper.cardViewBackgroundColor)
            cornerRadius = Utils.convertDpToPixel(4f, activity)
        }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup) =
        super.getView(position, convertView, parent).also(activity::applyFormTheme)

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup) =
        super.getDropDownView(position, convertView, parent).also(activity::applyFormTheme)

    companion object {
        @JvmStatic
        fun show(activity: BaseActivity, spinner: Spinner, choices: List<String>) {
            val adapter = ChoiceAdapter(activity, choices)
            spinner.adapter = adapter
            spinner.setPopupBackgroundDrawable(adapter.background)
        }

        /** Suggests [choices] for what is typed into [field]. */
        @JvmStatic
        fun show(activity: BaseActivity, field: AutoCompleteTextView, choices: List<String>) {
            val adapter = ChoiceAdapter(activity, choices)
            field.setAdapter(adapter)
            field.setDropDownBackgroundDrawable(adapter.background)
        }
    }
}
