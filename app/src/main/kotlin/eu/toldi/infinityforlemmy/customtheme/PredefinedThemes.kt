package eu.toldi.infinityforlemmy.customtheme

import android.content.Context
import eu.toldi.infinityforlemmy.R
import java.io.InputStream
import kotlin.reflect.KProperty1

/** The themes that come with the app. What they look like is in res/raw/themes.txt. */
class PredefinedThemes(private val context: Context) {
    companion object {
        private val names = listOf(
            R.string.theme_name_indigo, R.string.theme_name_indigo_dark, R.string.theme_name_indigo_amoled,
            R.string.theme_name_white, R.string.theme_name_white_dark, R.string.theme_name_white_amoled,
            R.string.theme_name_red, R.string.theme_name_red_dark, R.string.theme_name_red_amoled,
            R.string.theme_name_dracula, R.string.theme_name_calm_pastel,
            R.string.theme_name_dayfox, R.string.theme_name_nightfox, R.string.theme_name_carbonfox,
        )

        /** @return for each line of the table what it says about the themes, with 1 for "x" and 0 for "-" */
        @JvmStatic
        fun read(table: InputStream): Map<String, IntArray> = table.bufferedReader().useLines { lines ->
            lines.filter { it.isNotEmpty() && it[0] != '#' }.map { it.split(' ').filter(String::isNotEmpty) }.associate { cells ->
                cells[0] to IntArray(cells.size - 1) { readValue(cells[it + 1]) }
            }
        }

        private fun readValue(text: String) = when (text) {
            "x" -> 1
            "-" -> 0
            else -> text.padStart(8, 'F').toLong(16).toInt()
        }
    }

    private val table by lazy { read(context.resources.openRawResource(R.raw.themes)) }

    /** @param context gives their names in the language of the app */
    fun getAll(context: Context) = names.indices.map { create(it, context) }

    fun find(name: String) = names.indices.firstOrNull { context.getString(names[it]) == name }?.let { create(it, context) }

    /**
     * The theme that the app uses until the user chooses another one.
     *
     * @param type one of those of [CustomThemeWrapper]
     */
    fun getDefault(type: Int, context: Context = this.context) = create(type, context)

    fun getDefaultColor(type: Int, color: KProperty1<CustomTheme, Int>) = table.getValue(color.name)[type]

    fun getDefaultChoice(type: Int, choice: KProperty1<CustomTheme, Boolean>) = table.getValue(choice.name)[type] == 1

    private fun create(number: Int, context: Context): CustomTheme {
        val theme = CustomTheme(context.getString(names[number]))
        (ThemeItem.USES + ThemeItem.BARS).forEach { it.field.set(theme, table.getValue(it.field.name)[number] == 1) }
        ThemeItem.COLORS.forEach { it.field.set(theme, table.getValue(it.field.name)[number]) }
        return theme
    }
}
