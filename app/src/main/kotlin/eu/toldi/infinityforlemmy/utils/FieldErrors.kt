package eu.toldi.infinityforlemmy.utils

import android.widget.EditText
import androidx.annotation.StringRes
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputLayout

/** What a form says about a field that it cannot take as it is. */
object FieldErrors {
    /** The field goes on to have the focus, because it shows the text only then. */
    @JvmStatic
    fun show(field: EditText, @StringRes reason: Int) {
        field.error = field.context.getString(reason)
        field.requestFocus()
    }

    /** A field with a frame shows the text below it. A mark in the field itself would lie under its button. */
    @JvmStatic
    fun show(frame: TextInputLayout, @StringRes reason: Int) {
        frame.error = frame.context.getString(reason)
        frame.editText!!.requestFocus()
    }

    /** The text below these fields goes away as soon as the user changes them. */
    @JvmStatic
    fun hideOnChange(vararg frames: TextInputLayout) {
        for (frame in frames) frame.editText!!.doAfterTextChanged { frame.error = null }
    }
}
