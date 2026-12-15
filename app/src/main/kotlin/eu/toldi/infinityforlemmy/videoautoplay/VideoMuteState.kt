package eu.toldi.infinityforlemmy.videoautoplay

/**
 * The last mute choice for autoplaying videos, shared by every feed and post while the app runs.
 * It only applies when Remember Mute is on; until the reader changes it, each screen uses its own defaults.
 */
object VideoMuteState {
    @Volatile
    private var muted: Boolean? = null

    @JvmStatic
    fun get(): Boolean? = muted

    @JvmStatic
    fun set(isMuted: Boolean) {
        muted = isMuted
    }

    @JvmStatic
    fun clear() {
        muted = null
    }
}
