package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** Moves a comment in, and draws a line for each comment that it is below. */
class ThreadLinesView(context: Context, attributes: AttributeSet?) : View(context, attributes) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var colors = intArrayOf(Color.GRAY)
    private var depth = 0
    private var hasOneLine = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * @param colors of the lines, from the start
     * @param hasOneLine whether only the last line is there, which takes less room
     */
    fun show(depth: Int, colors: IntArray, hasOneLine: Boolean) {
        if (depth != this.depth || hasOneLine != this.hasOneLine) {
            requestLayout()
        }
        this.depth = depth
        this.colors = colors
        this.hasOneLine = hasOneLine
        paint.strokeWidth = (if (hasOneLine) 4 else 2) * density
        invalidate()
    }

    private val distance get() = (if (hasOneLine) 4 else 12) * density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = if (depth == 0) 0f else distance * depth + 4 * density
        // As high as the comment beside it.
        setMeasuredDimension(width.toInt(), resolveSize(0, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val lines = if (hasOneLine && depth > 0) depth..depth else 1..depth
        for (line in lines) {
            val start = distance * line
            val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - start else start
            paint.color = colors[(line - 1) % colors.size]
            canvas.drawLine(x, 0f, x, height.toFloat(), paint)
        }
    }
}
