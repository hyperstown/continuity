package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.customviews.LandscapeExpandedRoundedBottomSheetDialogFragment
import eu.toldi.infinityforlemmy.databinding.FragmentOptionsBottomSheetBinding
import eu.toldi.infinityforlemmy.databinding.ItemOptionBinding

/** A sheet with a list of options to choose one from. */
abstract class OptionsBottomSheetFragment : LandscapeExpandedRoundedBottomSheetDialogFragment() {
    private lateinit var list: LinearLayout

    /** Fills the list by calling [addOption]. */
    protected abstract fun addOptions()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = FragmentOptionsBottomSheetBinding.inflate(inflater, container, false)
        list = binding.options
        addOptions()
        return binding.root
    }

    /** To be called when there are other options than before. */
    protected fun changeOptions() {
        list.removeAllViews()
        addOptions()
    }

    /** Adds something that is not an option. */
    protected fun addView(view: View) = list.addView(view)

    /** Adds a line that says what the options below it are about. */
    protected fun addHeading(text: String) {
        val row = addRow(text)
        row.setTextColor((activity as BaseActivity).customThemeWrapper.secondaryTextColor)
        row.background = null
        ViewCompat.setAccessibilityHeading(row, true)
    }

    /**
     * @param icon 0 for none
     * @param isCurrent whether this is what applies now
     * @param closes whether choosing this closes the sheet
     */
    protected fun addOption(icon: Int, @StringRes title: Int, isCurrent: Boolean = false, closes: Boolean = true, onChosen: () -> Unit) {
        addOption(icon, getString(title), isCurrent, closes, onChosen)
    }

    protected fun addOption(icon: Int, title: String, isCurrent: Boolean = false, closes: Boolean = true, onChosen: () -> Unit) {
        val row = addRow(title)
        row.isSelected = isCurrent
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0,
            if (isCurrent) R.drawable.ic_round_check_circle_day_night_24dp else 0, 0)
        row.setOnClickListener {
            onChosen()
            if (closes) {
                dismiss()
            }
        }
    }

    private fun addRow(text: String): TextView {
        val row = ItemOptionBinding.inflate(LayoutInflater.from(list.context), list, true).root
        row.text = text
        (activity as BaseActivity).typeface?.let(row::setTypeface)
        return row
    }
}
