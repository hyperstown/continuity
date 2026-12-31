package eu.toldi.infinityforlemmy.inbox

import android.content.SharedPreferences
import android.graphics.Color
import androidx.annotation.StringRes
import androidx.core.graphics.ColorUtils
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils

/** What a message looks like in a conversation. */
data class MessageColor(val background: Int, val text: Int) {
    companion object {
        /** What somebody with normal eyesight needs to read a text, according to the Web Content Accessibility Guidelines. */
        private const val ENOUGH_CONTRAST = 4.5

        /** Names and values of the colours that the app offers. White texts can be read on all of them. */
        val OFFERED = listOf(
            R.string.color_blue to 0xFF2962FF.toInt(),
            R.string.color_light_blue to 0xFF0277BD.toInt(),
            R.string.color_teal to 0xFF00796B.toInt(),
            R.string.color_green to 0xFF2E7D32.toInt(),
            R.string.color_orange to 0xFFC2410C.toInt(),
            R.string.color_red to 0xFFD32F2F.toInt(),
            R.string.color_pink to 0xFFD81B60.toInt(),
            R.string.color_purple to 0xFF8E24AA.toInt(),
            R.string.color_brown to 0xFF6D4C41.toInt(),
            R.string.color_gray to 0xFF616161.toInt(),
        )

        /** @param below what shines through if the background is not opaque */
        fun on(background: Int, below: Int): MessageColor {
            val seen = ColorUtils.compositeColors(background, ColorUtils.setAlphaComponent(below, 255))
            val isWhiteReadable = ColorUtils.calculateContrast(Color.WHITE, seen) >= ENOUGH_CONTRAST
            return MessageColor(background, if (isWhiteReadable) Color.WHITE else Color.BLACK)
        }
    }
}

/** The sides of a conversation. The messages of each have one colour. */
enum class MessageSide(private val key: String, @StringRes val title: Int) {
    OWN(SharedPreferencesUtils.OWN_MESSAGE_COLOR, R.string.message_colors_own) {
        override fun getColorOf(theme: CustomThemeWrapper) = MessageColor(theme.sentMessageBackgroundColor, theme.sentMessageTextColor)
    },
    OTHER(SharedPreferencesUtils.OTHER_MESSAGE_COLOR, R.string.message_colors_other) {
        override fun getColorOf(theme: CustomThemeWrapper) =
            MessageColor(theme.receivedMessageBackgroundColor, theme.receivedMessageTextColor)
    };

    abstract fun getColorOf(theme: CustomThemeWrapper): MessageColor

    /** What the user wants instead of the colour of the theme, or null if that is fine. */
    fun getChoice(settings: SharedPreferences): Int? = if (settings.contains(key)) settings.getInt(key, 0) else null

    fun choose(settings: SharedPreferences, color: Int?) =
        settings.edit().apply { if (color == null) remove(key) else putInt(key, color) }.apply()

    fun getColor(settings: SharedPreferences, theme: CustomThemeWrapper) =
        getChoice(settings)?.let { MessageColor.on(it, theme.backgroundColor) } ?: getColorOf(theme)

    companion object {
        fun getColors(settings: SharedPreferences, theme: CustomThemeWrapper) = values().associateWith { it.getColor(settings, theme) }
    }
}
