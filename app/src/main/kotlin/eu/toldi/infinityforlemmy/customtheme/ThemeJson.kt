package eu.toldi.infinityforlemmy.customtheme

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import java.lang.reflect.Type

/**
 * Themes as text, to share them and to keep them in a backup. Apps with the same origin as this one understand it, too.
 *
 * @param getDefault gives the theme of the app for one of the types in [CustomThemeWrapper]
 */
class ThemeJson(private val getDefault: (Int) -> CustomTheme) : JsonSerializer<CustomTheme>, JsonDeserializer<CustomTheme> {
    val gson: Gson = GsonBuilder().registerTypeAdapter(CustomTheme::class.java, this).create()

    fun write(theme: CustomTheme): String = gson.toJson(theme)

    /** @return null if the text is not a theme */
    fun read(text: String): CustomTheme? = try {
        gson.fromJson(text, CustomTheme::class.java)
    } catch (e: JsonParseException) {
        null
    }

    override fun serialize(theme: CustomTheme, type: Type, context: JsonSerializationContext): JsonElement {
        val json = JsonObject()
        json.addProperty("name", theme.name)
        (ThemeItem.USES + ThemeItem.BARS).forEach { json.addProperty(it.field.name, it.field.get(theme)) }
        ThemeItem.COLORS.forEach { json.addProperty(it.field.name, "#%08X".format(it.field.get(theme))) }
        return json
    }

    /** What the text does not say is as in the theme of the app that is most like this one. */
    override fun deserialize(json: JsonElement, type: Type, context: JsonDeserializationContext): CustomTheme {
        val values = json as? JsonObject ?: throw JsonParseException("Not a theme")
        try {
            val name = values.get("name")?.asString.orEmpty()
            if (name.isBlank()) {
                throw JsonParseException("A theme without a name")
            }
            val uses = ThemeItem.USES.map { values.get(it.field.name)?.asBoolean == true }
            val theme = getDefault(uses.indexOf(true).coerceAtLeast(CustomThemeWrapper.LIGHT))
            theme.name = name
            ThemeItem.USES.forEachIndexed { i, use -> use.field.set(theme, uses[i]) }
            ThemeItem.BARS.forEach { item -> values.get(item.field.name)?.let { item.field.set(theme, it.asBoolean) } }
            ThemeItem.COLORS.forEach { item -> values.get(item.field.name)?.let { item.field.set(theme, readColor(it)) } }
            return theme
        } catch (e: IllegalStateException) {
            throw JsonParseException(e)
        } catch (e: UnsupportedOperationException) {
            throw JsonParseException(e)
        } catch (e: NumberFormatException) {
            throw JsonParseException(e)
        }
    }

    /** Backups of earlier versions have numbers. */
    private fun readColor(value: JsonElement): Int {
        val text = value.asString
        return if (text.startsWith("#")) text.drop(1).padStart(8, 'F').toLong(16).toInt() else value.asInt
    }
}
