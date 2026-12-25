package eu.toldi.infinityforlemmy.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import eu.toldi.infinityforlemmy.utils.DownloadFileName
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Where to save files.
 *
 * @param folder the one that the user has chosen, or null for those that the device has for pictures and videos
 * @param subfolder the name of a folder in it, or null
 */
internal class DownloadTarget(private val context: Context, private val folder: Uri?, private val subfolder: String?) {
    /** The folder is gone, or the app may not use it any more. */
    class FolderException(cause: Exception?) : IOException(cause)

    /** The device may be full. */
    class WriteException(cause: Exception?) : IOException(cause)

    internal companion object {
        private const val APP_FOLDER = "Continuity"

        /** @return a new file in the folder, with a number in its name if there is one with this name */
        @JvmStatic
        fun createFile(folder: File, name: String): File {
            val ending = name.lastIndexOf('.').let { if (it > 0) name.substring(it) else "" }
            var file = File(folder, name)
            var number = 1
            while (!file.createNewFile()) {
                file = File(folder, "${name.removeSuffix(ending)} (${number++})$ending")
            }
            return file
        }
    }

    private val resolver = context.contentResolver

    /**
     * @param write fills the file. If that fails, nothing is left of it.
     * @return the address of the file for other apps, or null if there is none
     */
    fun save(name: DownloadFileName, write: (OutputStream) -> Unit): Uri? = when {
        folder != null -> saveInFolder(folder, name, write)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> saveInCollection(name, write)
        else -> saveInPublicFolder(name, write)
    }

    private fun saveInFolder(tree: Uri, name: DownloadFileName, write: (OutputStream) -> Unit): Uri {
        val file = findFolder {
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val parent = if (subfolder == null) root else findIn(tree, subfolder)
                ?: DocumentsContract.createDocument(resolver, root, Document.MIME_TYPE_DIR, subfolder)
            // This finds a name that is not in use yet.
            parent?.let { DocumentsContract.createDocument(resolver, it, name.mimeType, name.name) }
        }
        fill({ resolver.openOutputStream(file) }, write) { DocumentsContract.deleteDocument(resolver, file) }
        return file
    }

    private fun findIn(tree: Uri, name: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        resolver.query(children, columns, null, null, null)?.use { rows ->
            while (rows.moveToNext()) {
                if (rows.getString(1) == name && rows.getString(2) == Document.MIME_TYPE_DIR) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, rows.getString(0))
                }
            }
        }
        return null
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveInCollection(name: DownloadFileName, write: (OutputStream) -> Unit): Uri {
        val collection = if (name.isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name.name)
            put(MediaStore.MediaColumns.MIME_TYPE, name.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, getPublicPath(name))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val file = findFolder { resolver.insert(collection, values) }
        fill({ resolver.openOutputStream(file) }, write) { resolver.delete(file, null, null) }
        resolver.update(file, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return file
    }

    private fun saveInPublicFolder(name: DownloadFileName, write: (OutputStream) -> Unit): Uri? {
        @Suppress("DEPRECATION")
        val folder = File(Environment.getExternalStorageDirectory(), getPublicPath(name))
        val file = findFolder { if (folder.isDirectory || folder.mkdirs()) createFile(folder, name.name) else null }
        fill({ FileOutputStream(file) }, write) { file.delete() }
        // Only then do other apps know of it.
        val address = LinkedBlockingQueue<Uri>()
        MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(name.mimeType)) { _, found -> found?.let(address::add) }
        return address.poll(10, TimeUnit.SECONDS)
    }

    private fun getPublicPath(name: DownloadFileName): String {
        val collection = if (name.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        return listOfNotNull(collection, APP_FOLDER, subfolder).joinToString("/")
    }

    /** @param create gives the new file, or null if that does not work */
    private fun <T : Any> findFolder(create: () -> T?): T = try {
        create()
    } catch (e: IOException) {
        throw FolderException(e)
    } catch (e: SecurityException) {
        throw FolderException(e)
    } catch (e: IllegalArgumentException) {
        throw FolderException(e)
    } catch (e: IllegalStateException) {
        throw FolderException(e)
    } ?: throw FolderException(null)

    private fun fill(open: () -> OutputStream?, write: (OutputStream) -> Unit, delete: () -> Unit) {
        var isDone = false
        try {
            val output = try {
                open()
            } catch (e: IOException) {
                throw WriteException(e)
            }
            (output ?: throw WriteException(null)).use(write)
            isDone = true
        } finally {
            if (!isDone) {
                delete()
            }
        }
    }
}
