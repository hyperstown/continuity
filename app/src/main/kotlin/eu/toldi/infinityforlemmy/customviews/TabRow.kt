package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.view.children
import com.google.android.material.tabs.TabLayout

/**
 * Tabs that share the width equally, as long as every name fits. If not, each gets what its name needs and an equal part of
 * the rest, and if there is no rest, they can be scrolled. Material's own would break a long name within a word.
 */
class TabRow(context: Context, attributes: AttributeSet?) : TabLayout(context, attributes) {
    private val row = getChildAt(0) as LinearLayout

    init {
        // A single tab is not wider than its name.
        row.gravity = Gravity.CENTER_HORIZONTAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val height = MeasureSpec.makeMeasureSpec(row.measuredHeight, MeasureSpec.EXACTLY)
        val tabs = row.children.toList()
        tabs.forEach { it.measure(MeasureSpec.UNSPECIFIED, height) }
        val room = measuredWidth - paddingLeft - paddingRight
        val areEqual = tabs.all { it.measuredWidth * tabs.size <= room }
        for (tab in tabs) {
            val parameters = tab.layoutParams as LinearLayout.LayoutParams
            parameters.width = if (areEqual) 0 else tab.measuredWidth
            parameters.weight = 1f
        }
        val width = maxOf(room, tabs.sumOf { it.measuredWidth })
        row.forceLayout()
        row.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val width = row.width
        super.onLayout(changed, left, top, right, bottom)
        if (row.width != width) {
            // A name can get longer, for example by a number. The open tab does not leave the screen then.
            setScrollPosition(selectedTabPosition, 0f, false)
        }
    }
}
