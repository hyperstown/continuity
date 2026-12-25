package eu.toldi.infinityforlemmy.bottomsheetfragments

import android.app.WallpaperManager
import android.os.Build
import androidx.annotation.RequiresApi
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.MediaActivity

/** Asks where the viewer's picture should be the wallpaper. */
@RequiresApi(Build.VERSION_CODES.N)
class WallpaperBottomSheetFragment : OptionsBottomSheetFragment() {
    override fun addOptions() {
        val viewer = activity as MediaActivity
        addOption(R.drawable.ic_wallpaper_home_screen_black_24dp, R.string.set_to_home_screen) {
            viewer.setWallpaper(WallpaperManager.FLAG_SYSTEM)
        }
        addOption(R.drawable.ic_wallpaper_lock_screen_black_24dp, R.string.set_to_lock_screen) {
            viewer.setWallpaper(WallpaperManager.FLAG_LOCK)
        }
        addOption(R.drawable.ic_wallpaper_both_black_24dp, R.string.set_to_both) {
            viewer.setWallpaper(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        }
    }
}
