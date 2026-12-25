package eu.toldi.infinityforlemmy.markdown

import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import eu.toldi.infinityforlemmy.markdown.CodeTokens.Kind
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonConfiguration

/**
 * Colours the code in blocks that name its language, as Lemmy's website does.
 *
 * @param textColor of the text around it, which tells how light the page is
 */
internal class CodeColors(@ColorInt textColor: Int) : AbstractMarkwonPlugin() {
    private val colors = if (ColorUtils.calculateLuminance(textColor) > 0.5) ON_DARK else ON_LIGHT

    override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
        builder.syntaxHighlight { language, code ->
            SpannableString(code).apply {
                CodeTokens.find(language, code).forEach { token ->
                    setSpan(ForegroundColorSpan(colors.getValue(token.kind)), token.start, token.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
    }

    // The colours of the themes are not made for this: on the grey behind code, many of them can hardly be read.
    private companion object {
        val ON_LIGHT = mapOf(Kind.COMMENT to 0xFF57606A.toInt(), Kind.TEXT to 0xFF0A3069.toInt(), Kind.NUMBER to 0xFF0550AE.toInt(),
            Kind.WORD to 0xFFB31D28.toInt(), Kind.ADDED to 0xFF116329.toInt(), Kind.REMOVED to 0xFF82071E.toInt())
        val ON_DARK = mapOf(Kind.COMMENT to 0xFF9AA4AF.toInt(), Kind.TEXT to 0xFFA5D6FF.toInt(), Kind.NUMBER to 0xFF79C0FF.toInt(),
            Kind.WORD to 0xFFFF8A80.toInt(), Kind.ADDED to 0xFF7EE787.toInt(), Kind.REMOVED to 0xFFFFA198.toInt())
    }
}
