package eu.toldi.infinityforlemmy.customviews

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.TooltipCompat
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.utils.Utils

/**
 * A round button for one of several colours.
 *
 * @param edge the colour of the line around it
 */
@SuppressLint("ViewConstructor")
class ColorSwatch(context: Context, name: String, private val edge: Int, onChosen: () -> Unit) : AppCompatRadioButton(context) {
    init {
        buttonDrawable = null
        contentDescription = name
        TooltipCompat.setTooltipText(this, name)
        layoutParams = ViewGroup.LayoutParams(pixels(48), pixels(48))
        setOnClickListener { onChosen() }
    }

    /** @param icon what to show as long as it is not chosen, 0 for nothing */
    fun show(color: Int, iconColor: Int, isChosen: Boolean, @DrawableRes icon: Int = 0) {
        val shownIcon = if (isChosen) R.drawable.ic_check_24dp else icon
        isChecked = isChosen
        background = LayerDrawable(listOfNotNull(
            InsetDrawable(ColorDot.create(context, color, edge), pixels(6)),
            if (shownIcon == 0) null else InsetDrawable(Utils.getTintedDrawable(context, shownIcon, iconColor), pixels(14)),
        ).toTypedArray())
    }

    private fun pixels(dp: Int) = (dp * resources.displayMetrics.density).toInt()
}
