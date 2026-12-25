package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.WebView
import androidx.core.view.inputmethod.EditorInfoCompat

/** A web page. */
class PageView(context: Context, attributes: AttributeSet?) : WebView(context, attributes) {
    /** Whether the keyboard should not learn from what the user types here. */
    var isAnonymous = false

    override fun onCreateInputConnection(info: EditorInfo): InputConnection? {
        val connection = super.onCreateInputConnection(info)
        if (isAnonymous) {
            info.imeOptions = info.imeOptions or EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        return connection
    }
}
