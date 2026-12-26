package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import kotlin.math.ceil

/**
 * The buttons below a post or a comment, and the numbers between them. If they do not all fit, the numbers first give up the
 * space around them. If that is not enough, the buttons in [optional] are left out.
 */
class ButtonRow(context: Context, attributes: AttributeSet?) : LinearLayout(context, attributes) {
    /** Buttons that the user can do without, because there is another way to do the same. The first one is left out first. */
    var optional = emptyList<View>()
        set(buttons) {
            if (field != buttons) {
                field = buttons
                requestLayout()
            }
        }

    private val spaceAroundNumber = 8 * resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val parts = children.filter { it.isVisible && it !is Space }.toList()
        for (part in parts) {
            part.layoutParams.width = LayoutParams.WRAP_CONTENT
            part.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        }
        var missing = parts.sumOf { it.measuredWidth } + paddingLeft + paddingRight - MeasureSpec.getSize(widthMeasureSpec)
        for (part in parts) {
            if (missing > 0 && part is TextView && part !is Button) {
                val needed = ceil(part.paint.measureText(part.text.toString()) + spaceAroundNumber).toInt()
                val given = minOf(missing, maxOf(0, part.measuredWidth - needed))
                part.layoutParams.width = part.measuredWidth - given
                missing -= given
            }
        }
        for (button in optional) {
            if (missing > 0 && button.isVisible) {
                button.layoutParams.width = 0
                missing -= button.measuredWidth
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
