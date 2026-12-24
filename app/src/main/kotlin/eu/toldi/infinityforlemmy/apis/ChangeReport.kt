package eu.toldi.infinityforlemmy.apis

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes

/**
 * Tells the user how a change went, even if they have left the screen by then.
 *
 * @param successText 0 if the user sees that it worked
 */
open class ChangeReport<T>(context: Context, @StringRes private val successText: Int, @StringRes private val failureText: Int) :
    ApiCall.Listener<T> {
    protected val context: Context = context.applicationContext

    override fun onSuccess(answer: T?) {
        if (successText != 0) {
            Toast.makeText(context, successText, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onFailure(failure: LoadFailure) {
        Toast.makeText(context, context.getString(failureText) + "\n" + failure.describe(context), Toast.LENGTH_LONG).show()
    }
}
