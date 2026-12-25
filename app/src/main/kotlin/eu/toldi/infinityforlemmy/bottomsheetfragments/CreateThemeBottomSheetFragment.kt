package eu.toldi.infinityforlemmy.bottomsheetfragments

import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.EditThemeActivity
import eu.toldi.infinityforlemmy.activities.ThemesActivity
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper

/** Asks what a new theme should start with. */
class CreateThemeBottomSheetFragment : OptionsBottomSheetFragment() {
    override fun addOptions() {
        val activity = requireActivity() as ThemesActivity
        addOption(R.drawable.ic_import_day_night_24dp, R.string.import_theme, onChosen = activity::importTheme)
        for ((type, icon, title) in listOf(
            Triple(CustomThemeWrapper.LIGHT, R.drawable.ic_light_theme_preference_24dp, R.string.create_light_theme),
            Triple(CustomThemeWrapper.DARK, R.drawable.ic_dark_theme_preference_24dp, R.string.create_dark_theme),
            Triple(CustomThemeWrapper.AMOLED, R.drawable.ic_amoled_theme_preference_24dp, R.string.create_amoled_theme),
        )) {
            addOption(icon, title) { startActivity(EditThemeActivity.create(activity, activity.themes.predefined.getDefault(type, activity))) }
        }
        addHeading(getString(R.string.create_theme_info))
    }
}
