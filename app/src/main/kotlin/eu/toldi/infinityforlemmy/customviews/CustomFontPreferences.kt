package eu.toldi.infinityforlemmy.customviews

import android.content.Context
import android.util.AttributeSet
import android.widget.ImageView
import android.widget.TextView
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceViewHolder
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreference
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity

// The rows of the settings, in the colors and the font of the app

class CustomFontPreference @JvmOverloads constructor(context: Context, attributes: AttributeSet? = null) : Preference(context, attributes) {
    /** Whether the icon has colors of its own, such as a flag. */
    var hasColorfulIcon = false

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        applyTheme(holder)
        if (hasColorfulIcon) {
            (holder.findViewById(android.R.id.icon) as? ImageView)?.colorFilter = null
        }
    }
}

class CustomFontListPreference @JvmOverloads constructor(context: Context, attributes: AttributeSet? = null) :
    ListPreference(context, attributes) {
    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        applyTheme(holder)
    }
}

class CustomFontEditTextPreference @JvmOverloads constructor(context: Context, attributes: AttributeSet? = null) :
    EditTextPreference(context, attributes) {
    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        applyTheme(holder)
    }
}

class CustomFontSeekBarPreference @JvmOverloads constructor(context: Context, attributes: AttributeSet? = null) :
    SeekBarPreference(context, attributes) {
    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        applyTheme(holder)
    }
}

class CustomFontSwitchPreference @JvmOverloads constructor(context: Context, attributes: AttributeSet? = null) :
    SwitchPreference(context, attributes) {
    init {
        widgetLayoutResource = R.layout.preference_switch
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        applyTheme(holder)
    }
}

class CustomFontPreferenceCategory @JvmOverloads constructor(context: Context, attributes: AttributeSet? = null) :
    PreferenceCategory(context, attributes) {
    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        applyTheme(holder)
    }
}

/** What cannot be used now is as pale as Material Design has it. What only informs has a pale icon. */
private fun Preference.applyTheme(row: PreferenceViewHolder) {
    val activity = BaseActivity.of(context) ?: return
    val theme = activity.customThemeWrapper
    val isHeading = this is PreferenceCategory
    // Headings say of themselves that they are not enabled.
    val opacity = if (isEnabled || isHeading) 1f else 0.38f
    fun show(id: Int, color: Int) = (row.findViewById(id) as? TextView)?.let {
        it.setTextColor(color)
        it.alpha = opacity
        activity.typeface?.let(it::setTypeface)
    }
    show(android.R.id.title, if (isHeading) theme.colorAccent else theme.primaryTextColor)
    show(android.R.id.summary, theme.secondaryTextColor)
    (row.findViewById(android.R.id.icon) as? ImageView)?.let {
        it.setColorFilter(if (isSelectable) theme.primaryIconColor else theme.secondaryTextColor)
        it.alpha = opacity
    }
}
