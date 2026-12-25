package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.core.widget.NestedScrollView

/** Something that is only there to be looked at: it scrolls, but nothing in it does anything. Takes two fifths of the screen at most. */
class InertScrollView(context: Context, attributes: AttributeSet?) : NestedScrollView(context, attributes) {
    init {
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onInterceptTouchEvent(event: MotionEvent) = true

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val highest = resources.displayMetrics.heightPixels * 2 / 5
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(highest, MeasureSpec.AT_MOST))
    }
}
