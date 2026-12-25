package eu.toldi.infinityforlemmy.settings

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.StringRes
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.LinkResolverActivity
import eu.toldi.infinityforlemmy.customviews.CustomFontPreference
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceCategory
import eu.toldi.infinityforlemmy.customviews.CustomFontSwitchPreference

/** Adds a line that shows what is chosen now and offers all [choices] on a tap. */
internal fun <T> PreferenceScreen.addChoice(
    @StringRes title: Int, choices: List<T>, name: (T) -> String, read: () -> T, write: (T) -> Unit
): Preference {
    val preference = CustomFontPreference(context)
    preference.setTitle(title)
    preference.summary = name(read())
    preference.setOnPreferenceClickListener {
        MaterialAlertDialogBuilder(context, R.style.MaterialAlertDialogTheme)
            .setTitle(title)
            .setSingleChoiceItems(choices.map(name).toTypedArray(), choices.indexOf(read())) { dialog, position ->
                dialog.dismiss()
                write(choices[position])
                preference.summary = name(choices[position])
            }
            .show()
        true
    }
    addPreference(preference)
    return preference
}

/** Adds a switch for the setting with this key. [onChanged] is called when the new value has been stored. */
internal fun PreferenceScreen.addSwitch(
    @StringRes title: Int, key: String, default: Boolean, onChanged: (Boolean) -> Unit = {}
): SwitchPreference {
    val preference = CustomFontSwitchPreference(context)
    preference.key = key
    preference.setTitle(title)
    preference.setDefaultValue(default)
    preference.setOnPreferenceChangeListener { _, value ->
        // Android stores the value after this.
        Handler(Looper.getMainLooper()).post { onChanged(value as Boolean) }
        true
    }
    addPreference(preference)
    return preference
}

/** Adds a line that explains something. */
internal fun PreferenceScreen.addInfo(@StringRes text: Int) {
    addPreference(CustomFontPreference(context).apply {
        setIcon(R.drawable.ic_info_preference_24dp)
        setSummary(text)
        isSelectable = false
    })
}

/** Adds a line that opens the link, if there is one. */
internal fun PreferenceScreen.addLink(title: String, summary: String?, link: String?): CustomFontPreference {
    val preference = CustomFontPreference(context)
    preference.title = title
    preference.summary = summary
    preference.isSelectable = link != null
    preference.intent = link?.let { Intent(context, LinkResolverActivity::class.java).setData(Uri.parse(it)) }
    addPreference(preference)
    return preference
}

/** Adds a heading for the lines that follow. */
internal fun PreferenceScreen.addHeading(@StringRes title: Int): Preference {
    val heading = CustomFontPreferenceCategory(context)
    heading.setTitle(title)
    addPreference(heading)
    return heading
}
