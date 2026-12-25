package eu.toldi.infinityforlemmy.markdown

import android.graphics.Canvas
import android.graphics.Paint
import android.text.style.ReplacementSpan
import org.commonmark.node.CustomNode
import org.commonmark.node.Text
import kotlin.math.roundToInt

/**
 * A text with a small one above it, which mostly says how to pronounce it. Where that cannot be drawn, the small one follows in brackets.
 */
class RubyNode(val base: String, val reading: String) : CustomNode() {
    init {
        appendChild(Text("$base($reading)"))
    }

    companion object {
        /** @param readings one for the whole text, or as in `{漢字|かん|じ}` one for each of its signs */
        @JvmStatic
        fun read(base: String, readings: String): List<RubyNode> {
            val parts = readings.split('|')
            if (parts.size != base.codePointCount(0, base.length)) {
                return listOf(RubyNode(base, readings))
            }
            var start = 0
            return parts.map { reading ->
                val end = base.offsetByCodePoints(start, 1)
                RubyNode(base.substring(start, end), reading).also { start = end }
            }
        }
    }
}

/** Draws a [RubyNode]. */
internal class RubySpan(private val base: String, private val reading: String) : ReplacementSpan() {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, metrics: Paint.FontMetricsInt?): Int {
        if (metrics != null) {
            paint.getFontMetricsInt(metrics)
            val room = paint.whileSmall { it.descent() - it.ascent() }.roundToInt()
            metrics.ascent -= room
            metrics.top -= room
        }
        return measure(paint).roundToInt()
    }

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val width = measure(paint)
        canvas.drawText(base, x + (width - paint.measureText(base)) / 2, y.toFloat(), paint)
        val baseTop = y + paint.ascent()
        paint.whileSmall { canvas.drawText(reading, x + (width - it.measureText(reading)) / 2, baseTop - it.descent(), it) }
    }

    private fun measure(paint: Paint) = maxOf(paint.measureText(base), paint.whileSmall { it.measureText(reading) })

    private inline fun <T> Paint.whileSmall(use: (Paint) -> T): T {
        val size = textSize
        textSize = size / 2
        return try {
            use(this)
        } finally {
            textSize = size
        }
    }
}
