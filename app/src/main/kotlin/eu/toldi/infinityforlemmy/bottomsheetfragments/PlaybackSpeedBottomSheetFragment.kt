package eu.toldi.infinityforlemmy.bottomsheetfragments

import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.MediaActivity

/** Asks how fast the viewer's video should play. */
class PlaybackSpeedBottomSheetFragment : OptionsBottomSheetFragment() {
    override fun addOptions() {
        val video = (activity as MediaActivity).video
        val names = resources.getStringArray(R.array.default_playback_speed)
        val speeds = resources.getStringArray(R.array.default_playback_speed_values).map(String::toInt)
        for ((name, speed) in names.zip(speeds)) {
            addOption(R.drawable.ic_playback_speed_24dp, name, isCurrent = video?.speed == speed) { video?.speed = speed }
        }
    }
}
