package eu.toldi.infinityforlemmy.media

import android.util.LruCache

/** What the app keeps in mind about videos until it ends. */
object VideoMemory {
    /** What the user last decided about the sound in lists, or null. It only counts if they want it to be remembered. */
    @JvmStatic
    var isMuted: Boolean? = null

    /** The width of videos divided by their height, by the link of the post. */
    internal val shapes = LruCache<String, Float>(200)

    /** How far videos were played, in milliseconds, by their address. */
    internal val places = LruCache<String, Long>(200)
}
