package eu.toldi.infinityforlemmy.font

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import java.io.File
import java.io.IOException

/** The fonts that the user takes from files instead of using the app's. */
class OwnFonts(private val context: Context, private val settings: SharedPreferences) {
    /** What there can be an own font for, with the settings for the family and for the name of the file. */
    enum class Use(internal val familyKey: String, val nameKey: String, internal val file: String) {
        APP(SharedPreferencesUtils.FONT_FAMILY_KEY, SharedPreferencesUtils.CUSTOM_FONT_FAMILY_KEY, "font_family.ttf"),
        TITLES(SharedPreferencesUtils.TITLE_FONT_FAMILY_KEY, SharedPreferencesUtils.CUSTOM_TITLE_FONT_FAMILY_KEY, "title_font_family.ttf"),
        CONTENT(SharedPreferencesUtils.CONTENT_FONT_FAMILY_KEY, SharedPreferencesUtils.CUSTOM_CONTENT_FONT_FAMILY_KEY, "content_font_family.ttf")
    }

    private val loaded = mutableMapOf<Use, Typeface?>()

    fun isUsed(use: Use) = settings.getString(use.familyKey, null) == FontFamily.Custom.name

    /** Null while one of the app's fonts is used, or when there is no file with a font. */
    @Synchronized
    fun get(use: Use): Typeface? {
        if (!isUsed(use)) {
            return null
        }
        if (use !in loaded) {
            loaded[use] = read(fileOf(use))
        }
        return loaded[use]
    }

    fun areMissing() = Use.values().any { isUsed(it) && get(it) == null }

    /** The name of the file that the font came from. */
    fun getName(use: Use): String? = settings.getString(use.nameKey, null)

    /** Takes the font out of a file, which takes a while. If there is none in it, the one from before stays and this is false. */
    @Throws(IOException::class)
    fun replace(use: Use, source: Uri): Boolean {
        val copy = File.createTempFile("font", null, context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("No content: $source")
            input.use { from -> copy.outputStream().use { from.copyTo(it) } }
            val font = read(copy) ?: return false
            val file = File(folder, use.file)
            folder.mkdirs()
            if (!copy.renameTo(file)) {
                throw IOException("Could not store $file")
            }
            synchronized(this) { loaded[use] = font }
            settings.edit().putString(use.nameKey, nameOf(source)).apply()
            return true
        } catch (e: SecurityException) {
            throw IOException(e)
        } finally {
            copy.delete()
        }
    }

    private val folder get() = File(context.filesDir, "fonts")

    /** Fonts used to be in the app's folder on the shared storage, where other apps can change them before Android 11. */
    private fun fileOf(use: Use): File {
        val file = File(folder, use.file)
        val old = if (file.exists()) null else context.getExternalFilesDir("fonts")?.resolve(use.file)
        if (old != null && old.exists()) {
            try {
                old.copyTo(file)
                old.delete()
            } catch (e: IOException) {
                file.delete()
            }
        }
        return file
    }

    private fun read(file: File): Typeface? = when {
        !file.exists() -> null
        // The other way gives the default font for a file without one since Android 9.
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> Typeface.Builder(file).build()
        else -> try {
            Typeface.createFromFile(file)
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun nameOf(source: Uri): String? =
        context.contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: source.lastPathSegment
}
