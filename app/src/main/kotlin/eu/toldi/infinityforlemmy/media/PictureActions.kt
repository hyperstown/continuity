package eu.toldi.infinityforlemmy.media

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.utils.DownloadFileName
import eu.toldi.infinityforlemmy.utils.SharedFiles
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import javax.inject.Inject

/** Gives pictures to other apps and to the home screen. */
class PictureActions(private val activity: BaseActivity) {
    @Inject
    lateinit var executor: Executor

    private val wallpaper = WallpaperManager.getInstance(activity)

    init {
        (activity.application as Infinity).appComponent.inject(this)
    }

    fun share(media: Media) = copyFile(media) { address, type ->
        val intent = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, address)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // This lets the list of apps show the picture.
        intent.clipData = ClipData.newUri(activity.contentResolver, null, address)
        try {
            activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.share)))
        } catch (e: ActivityNotFoundException) {
            say(R.string.no_app)
        }
    }

    /** The app that the user pastes it into may read the file then. */
    fun copy(media: Media) = copyFile(media) { address, _ ->
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newUri(activity.contentResolver, media.fileName, address))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            say(R.string.copy_success)
        }
    }

    fun canSetWallpaper() = wallpaper.isWallpaperSupported && (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || wallpaper.isSetWallpaperAllowed)

    /** @param screens those of [WallpaperManager] that get it. Before Android 7, all do. */
    @SuppressLint("MissingPermission")
    fun setAsWallpaper(media: Media, screens: Int) {
        val size = Point()
        activity.windowManager.defaultDisplay.getRealSize(size)
        val picture = Glide.with(activity).asBitmap().load(media.address).override(size.x, size.y).centerCrop()
        load(picture, R.string.error_set_wallpaper) { bitmap ->
            val hasWorked = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) wallpaper.setBitmap(bitmap, null, true, screens) else wallpaper.setBitmap(bitmap)
                true
            } catch (e: IOException) {
                false
            }
            activity.runOnUiThread { say(if (hasWorked) R.string.wallpaper_set else R.string.error_set_wallpaper) }
        }
    }

    /** @param use gets the address of the copy and its type */
    private fun copyFile(media: Media, use: (Uri, String) -> Unit) {
        load(Glide.with(activity).downloadOnly().load(media.address), R.string.cannot_save_image) { file ->
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            val name = DownloadFileName.resolve(media.fileName, "image/jpeg", options.outMimeType)
            val copy = SharedFiles.create(activity, name.name)
            val hasWorked = try {
                file.copyTo(copy, overwrite = true)
                true
            } catch (e: IOException) {
                false
            }
            activity.runOnUiThread {
                if (!hasWorked) {
                    say(R.string.cannot_save_image)
                } else if (!activity.isDestroyed) {
                    use(SharedFiles.addressOf(activity, copy), name.mimeType)
                }
            }
        }
    }

    /** @param use runs in the background */
    private fun <T : Any> load(request: RequestBuilder<T>, failureText: Int, use: (T) -> Unit) {
        request.into(object : CustomTarget<T>() {
            override fun onResourceReady(result: T, transition: Transition<in T>?) = executor.execute { use(result) }

            override fun onLoadFailed(placeholder: Drawable?) = say(failureText)

            override fun onLoadCleared(placeholder: Drawable?) {}
        })
    }

    private fun say(text: Int) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
}
