package eu.toldi.infinityforlemmy.utils

import android.content.Context
import android.content.SharedPreferences

/**
 * Says when something happened, the way the settings want it.
 *
 * @param isElapsed whether to say how long ago that was, instead of the date
 * @param format of the date
 */
class TimeWriter(private val context: Context, private val isElapsed: Boolean, private val format: String) {
    constructor(context: Context, settings: SharedPreferences) : this(
        context,
        settings.getBoolean(SharedPreferencesUtils.SHOW_ELAPSED_TIME_KEY, false),
        settings.getString(SharedPreferencesUtils.TIME_FORMAT_KEY, SharedPreferencesUtils.TIME_FORMAT_DEFAULT_VALUE)!!,
    )

    @Suppress("DEPRECATION")
    private val locale = context.resources.configuration.locale

    fun write(millis: Long): String =
        if (isElapsed) Utils.getElapsedTime(context, millis) else Utils.getFormattedTime(locale, millis, format)
}
