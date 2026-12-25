package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

/** A list that is only there to be looked at: it scrolls, but nothing in it does anything. */
class InertRecyclerView @JvmOverloads constructor(context: Context, attributes: AttributeSet? = null) : RecyclerView(context, attributes) {
    init {
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        super.onInterceptTouchEvent(event)
        return true
    }
}
