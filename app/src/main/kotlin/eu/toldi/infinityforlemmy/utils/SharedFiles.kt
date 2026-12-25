package eu.toldi.infinityforlemmy.utils

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.TimeUnit

/** Copies of files that the user gives to other apps. */
object SharedFiles {
    private const val FOLDER = "shared"

    /** Where to write the copy to. */
    @JvmStatic
    fun create(context: Context, name: String): File {
        val folder = File(context.cacheDir, FOLDER)
        folder.mkdirs()
        // The apps have read the older ones by now.
        val yesterday = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        folder.listFiles()?.filter { it.lastModified() < yesterday }?.forEach(File::delete)
        return File(folder, name)
    }

    /** What other apps find the copy with. They also need [android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION]. */
    @JvmStatic
    fun addressOf(context: Context, file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
}
