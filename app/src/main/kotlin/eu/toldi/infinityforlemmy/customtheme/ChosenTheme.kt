package eu.toldi.infinityforlemmy.customtheme

import android.content.SharedPreferences
import kotlin.reflect.KProperty1

/**
 * The theme that the user has chosen for the light, the dark or the black look, whichever the app shows now.
 *
 * @param settings the colours of these three, as [Themes] has written them
 */
class ChosenTheme(private val settings: List<SharedPreferences>, private val predefined: PredefinedThemes) : CustomThemeWrapper() {
    private var type = LIGHT

    override fun setThemeType(type: Int) {
        this.type = type
    }

    override fun get(color: KProperty1<CustomTheme, Int>): Int {
        val key = Themes.getKey(color)
        return if (settings[type].contains(key)) settings[type].getInt(key, 0) else predefined.getDefaultColor(type, color)
    }

    override fun isSet(choice: KProperty1<CustomTheme, Boolean>): Boolean {
        val key = Themes.getKey(choice)
        return if (settings[type].contains(key)) settings[type].getBoolean(key, false) else predefined.getDefaultChoice(type, choice)
    }
}

/** A theme that is not in use, to see what the app would look like. */
class PreviewedTheme(private val theme: CustomTheme) : CustomThemeWrapper() {
    override fun get(color: KProperty1<CustomTheme, Int>) = color.get(theme)

    override fun isSet(choice: KProperty1<CustomTheme, Boolean>) = choice.get(theme)
}
