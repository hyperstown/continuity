package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable

object ColorDot {
    /** @return a disc in this colour, with an edge that sets it apart from a background of the same colour */
    fun create(context: Context, color: Int, edgeColor: Int): Drawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(context.resources.displayMetrics.density.toInt(), edgeColor)
    }
}
