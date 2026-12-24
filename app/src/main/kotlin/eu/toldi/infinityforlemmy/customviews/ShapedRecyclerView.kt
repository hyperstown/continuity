package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.roundToInt

/** A list that is as high as its shape asks for, like a [PictureView]. */
class ShapedRecyclerView(context: Context, attributes: AttributeSet?) : RecyclerView(context, attributes) {
    /** The height divided by the width; 0 if the layout sets the height. */
    var shape = 0f
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val height = (MeasureSpec.getSize(widthSpec) * shape).roundToInt()
        super.onMeasure(widthSpec, if (height > 0) MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY) else heightSpec)
    }
}
