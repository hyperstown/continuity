package eu.toldi.infinityforlemmy.settings

import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.SwitchPreference
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.EditThemeActivity
import eu.toldi.infinityforlemmy.activities.ThemesActivity
import eu.toldi.infinityforlemmy.bottomsheetfragments.MessageColorsBottomSheetFragment
import eu.toldi.infinityforlemmy.customtheme.MaterialYou
import eu.toldi.infinityforlemmy.customtheme.Themes
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.events.RecreateActivityEvent
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import javax.inject.Inject
import javax.inject.Named

/** Which themes the app uses, and when. */
class ThemePreferenceFragment : CustomFontPreferenceFragmentCompat() {
    @Inject
    @field:Named("default")
    lateinit var settings: SharedPreferences
    @Inject
    lateinit var themes: Themes
    @Inject
    lateinit var materialYou: MaterialYou

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        (activity.application as Infinity).appComponent.inject(this)
        setPreferencesFromResource(R.xml.theme_preferences, rootKey)
        prepareNightMode()
        showThemesInUse()
        findPreference<Preference>(SharedPreferencesUtils.MANAGE_THEMES)!!.intent = Intent(activity, ThemesActivity::class.java)
        findPreference<Preference>(SharedPreferencesUtils.MESSAGE_COLORS)!!.setOnPreferenceClickListener {
            MessageColorsBottomSheetFragment.show(parentFragmentManager)
            true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            prepareMaterialYou()
        } else {
            findPreference<Preference>("material_you_category")!!.isVisible = false
        }
    }

    private fun prepareNightMode() {
        // Before Android 10, the battery saver decides.
        val hasSystemTheme = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        findPreference<ListPreference>(SharedPreferencesUtils.THEME_KEY)!!.apply {
            setEntries(if (hasSystemTheme) R.array.settings_theme_q else R.array.settings_theme)
            setOnPreferenceChangeListener { _, chosen ->
                // The screens read it when they start again, which may be before Android would store it.
                value = chosen as String
                AppCompatDelegate.setDefaultNightMode(when (chosen) {
                    "0" -> AppCompatDelegate.MODE_NIGHT_NO
                    "1" -> AppCompatDelegate.MODE_NIGHT_YES
                    else -> if (hasSystemTheme) AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM else AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY
                })
                true
            }
        }
        findPreference<SwitchPreference>(SharedPreferencesUtils.AMOLED_DARK_KEY)!!.apply {
            setOnPreferenceChangeListener { _, isWanted ->
                isChecked = isWanted as Boolean
                if (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) {
                    EventBus.getDefault().post(RecreateActivityEvent())
                }
                true
            }
        }
    }

    /** Offers to change the user's own themes. Those of the app stay as they are. */
    private fun showThemesInUse() {
        val keys = listOf(SharedPreferencesUtils.CUSTOMIZE_LIGHT_THEME, SharedPreferencesUtils.CUSTOMIZE_DARK_THEME,
            SharedPreferencesUtils.CUSTOMIZE_AMOLED_THEME)
        keys.forEachIndexed { type, key ->
            val preference = findPreference<Preference>(key)!!
            themes.getUsed(type).observe(this) { theme ->
                preference.isVisible = theme != null
                preference.summary = theme?.name
                preference.intent = theme?.let { EditThemeActivity.edit(activity, it) }
            }
        }
    }

    private fun prepareMaterialYou() {
        val update = findPreference<Preference>(SharedPreferencesUtils.APPLY_MATERIAL_YOU)!!
        update.isVisible = settings.getBoolean(SharedPreferencesUtils.ENABLE_MATERIAL_YOU, false)
        update.setOnPreferenceClickListener {
            materialYou.apply()
            true
        }
        findPreference<Preference>(SharedPreferencesUtils.ENABLE_MATERIAL_YOU)!!.setOnPreferenceChangeListener { _, isWanted ->
            update.isVisible = isWanted as Boolean
            if (isWanted) {
                materialYou.apply()
            }
            true
        }
    }
}
