package eu.toldi.infinityforlemmy.settings

import android.content.SharedPreferences
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.preference.Preference
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.navigation.FeedAction
import eu.toldi.infinityforlemmy.navigation.NavigationSettings
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import javax.inject.Inject
import javax.inject.Named

/** What the bottom bar and the round button do. */
class CustomizeBottomAppBarFragment : CustomFontPreferenceFragmentCompat() {
    @Inject
    @field:Named("bottom_app_bar")
    lateinit var preferences: SharedPreferences

    @Inject
    @field:Named("current_account")
    lateinit var currentAccount: SharedPreferences

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        (requireActivity().application as Infinity).appComponent.inject(this)
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
        val isSignedIn = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null) != null
        addPage(R.string.settings_main_activity_bottom_app_bar_group_summary, NavigationSettings(preferences, true, isSignedIn))
        addPage(R.string.settings_other_activities_bottom_app_bar_group_summary, NavigationSettings(preferences, false, isSignedIn))
    }

    private fun addPage(@StringRes title: Int, settings: NavigationSettings) {
        preferenceScreen.addHeading(title)
        val buttons = mutableListOf<Preference>()
        fun showUsedButtons() = buttons.forEachIndexed { position, button -> button.isVisible = position < settings.barSize }

        preferenceScreen.addChoice(R.string.settings_bottom_app_bar_option_count, listOf(2, 4), Int::toString, { settings.barSize }) {
            settings.barSize = it
            showUsedButtons()
        }
        TITLES.forEachIndexed { position, buttonTitle ->
            buttons += preferenceScreen.addChoice(buttonTitle, settings.barChoices, ::name, { settings.getBarAction(position) }) {
                settings.setBarAction(position, it)
            }
        }
        showUsedButtons()
        preferenceScreen.addChoice(R.string.settings_bottom_app_bar_fab, settings.buttonChoices, ::name, { settings.button }) { settings.button = it }
    }

    private fun name(action: FeedAction) = getString(action.title)

    private companion object {
        val TITLES = listOf(R.string.settings_bottom_app_bar_option_1, R.string.settings_bottom_app_bar_option_2,
            R.string.settings_bottom_app_bar_option_3, R.string.settings_bottom_app_bar_option_4)
    }
}
