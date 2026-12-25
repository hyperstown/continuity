package eu.toldi.infinityforlemmy.customviews

import android.app.Activity
import android.widget.SeekBar
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.databinding.DialogColorPickerBinding

/** Lets the user choose a colour and how opaque it is. */
object ColorPickerDialog {
    /**
     * @param color the one to start with
     * @param onChosen gets the one that the user wants
     */
    fun show(activity: Activity, @StringRes title: Int, color: Int, onChosen: (Int) -> Unit) {
        val views = DialogColorPickerBinding.inflate(activity.layoutInflater)
        val code = views.colorCode.editText!!
        // In the order of a colour's bytes
        val bars = listOf(views.colorAlpha, views.colorRed, views.colorGreen, views.colorBlue)
        val confirm = MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(title)
            .setView(views.root)
            .setPositiveButton(R.string.ok) { _, _ -> read(code.text.toString())?.let(onChosen) }
            .setNegativeButton(R.string.cancel, null)
            .show()
            .getButton(AlertDialog.BUTTON_POSITIVE)

        code.doAfterTextChanged { text ->
            val chosen = read(text.toString())
            confirm.isEnabled = chosen != null
            if (chosen != null) {
                views.colorSample.setBackgroundColor(chosen)
                bars.forEachIndexed { position, bar -> bar.progress = chosen shr (24 - 8 * position) and 0xFF }
            }
        }
        val listener = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, isFromUser: Boolean) {
                if (isFromUser) {
                    code.setText(write(bars.fold(0) { sum, it -> sum shl 8 or it.progress }))
                }
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}

            override fun onStopTrackingTouch(bar: SeekBar) {}
        }
        bars.forEach { it.setOnSeekBarChangeListener(listener) }
        code.setText(write(color))
    }

    private fun write(color: Int) = "%08X".format(color)

    /** @param code RRGGBB, or AARRGGBB */
    private fun read(code: String): Int? = when (code.length) {
        6 -> code.toLongOrNull(16)?.let { 0xFF000000 or it }?.toInt()
        8 -> code.toLongOrNull(16)?.toInt()
        else -> null
    }
}
