package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.roundToInt

/**
 * A picture that is as high as its shape asks for, also before it is loaded, so that nothing below it has to move. It
 * respects its maximum height.
 */
class PictureView(context: Context, attributes: AttributeSet?) : AppCompatImageView(context, attributes) {
    /** The height divided by the width; 0 while it is unknown, or if the layout sets the height. */
    var shape = 0f
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        if (shape > 0 && width > 0) {
            setMeasuredDimension(width, (width * shape).roundToInt().coerceAtMost(maxHeight))
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }
}
