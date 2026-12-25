package eu.toldi.infinityforlemmy.media

import java.io.File
import java.io.IOException

/** Tells animations from still pictures, for which their names are not enough. */
object MovingPicture {
    /** In a WebP file, this byte tells what follows, and this bit of it stands for an animation. */
    private const val WEBP_FLAGS = 20
    private const val WEBP_IS_ANIMATED = 0x02

    @JvmStatic
    fun isIn(file: File): Boolean = try {
        val start = ByteArray(WEBP_FLAGS + 1)
        file.inputStream().use { it.read(start) }
        isStartOfOne(start)
    } catch (e: IOException) {
        false
    }

    @JvmStatic
    fun isStartOfOne(start: ByteArray): Boolean {
        fun has(text: String, at: Int) = start.size >= at + text.length && text.indices.all { start[at + it].toInt() == text[it].code }
        return has("GIF8", 0)
                || has("RIFF", 0) && has("WEBPVP8X", 8) && start.size > WEBP_FLAGS && start[WEBP_FLAGS].toInt() and WEBP_IS_ANIMATED != 0
    }
}
