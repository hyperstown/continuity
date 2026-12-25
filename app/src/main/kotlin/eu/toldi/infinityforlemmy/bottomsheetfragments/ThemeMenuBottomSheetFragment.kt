package eu.toldi.infinityforlemmy.bottomsheetfragments

import androidx.core.os.bundleOf
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.EditThemeActivity
import eu.toldi.infinityforlemmy.activities.ThemePreviewActivity
import eu.toldi.infinityforlemmy.activities.ThemesActivity
import eu.toldi.infinityforlemmy.customtheme.CustomTheme
import eu.toldi.infinityforlemmy.customtheme.ThemeItem

/** What the user can do with a theme. */
class ThemeMenuBottomSheetFragment : OptionsBottomSheetFragment() {
    companion object {
        private const val THEME = "theme"
        private const val IS_OWN = "is_own"
        private const val USES = "uses"

        /**
         * @param isOwn whether the user has made the theme
         * @param uses what the app uses it for now: one for each of [ThemeItem.USES]
         */
        fun show(activity: ThemesActivity, theme: CustomTheme, isOwn: Boolean, uses: List<Boolean>) {
            val sheet = ThemeMenuBottomSheetFragment()
            sheet.arguments = bundleOf(THEME to theme, IS_OWN to isOwn, USES to uses.toBooleanArray())
            sheet.show(activity.supportFragmentManager, null)
        }
    }

    override fun addOptions() {
        val activity = requireActivity() as ThemesActivity
        val arguments = requireArguments()
        @Suppress("DEPRECATION")
        val theme = arguments.getSerializable(THEME) as CustomTheme
        val isOwn = arguments.getBoolean(IS_OWN)
        val uses = arguments.getBooleanArray(USES)!!

        addHeading(theme.name)
        val icons = listOf(R.drawable.ic_light_theme_preference_24dp, R.drawable.ic_dark_theme_preference_24dp,
            R.drawable.ic_amoled_theme_preference_24dp)
        ThemeItem.USES.forEachIndexed { type, use ->
            addOption(icons[type], use.title, isCurrent = uses[type]) {
                if (!uses[type]) {
                    activity.use(theme, isOwn, type)
                }
            }
        }
        addOption(R.drawable.ic_preview_24dp, R.string.action_preview) { startActivity(ThemePreviewActivity.intent(activity, theme)) }
        if (isOwn) {
            addOption(R.drawable.ic_edit_24dp, R.string.edit_theme) { startActivity(EditThemeActivity.edit(activity, theme)) }
            addOption(R.drawable.ic_edit_24dp, R.string.change_theme_name) { activity.rename(theme) }
            addOption(R.drawable.ic_share_24dp, R.string.share_theme) { activity.shareText(activity.themes.json.write(theme)) }
            addOption(R.drawable.ic_copy_24dp, R.string.copy_theme) { activity.copyText(activity.themes.json.write(theme)) }
            addOption(R.drawable.ic_delete_24dp, R.string.delete_theme) { activity.askToDelete(theme) }
        }
    }
}
