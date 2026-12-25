package eu.toldi.infinityforlemmy.settings

import android.os.Bundle
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat

/** The apps that this one continues, and whose pictures it shows. */
class CreditsPreferenceFragment : CustomFontPreferenceFragmentCompat() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
        add(R.string.settings_credits_eternity_title, R.string.settings_credits_eternity_summary, "https://github.com/Bazsalanszky/Eternity")
        add(R.string.original_app, R.string.settings_credits_original_app_description, "https://www.reddit.com/user/Hostilenemy/")
        add(R.string.settings_credits_new_icon, R.string.settings_credits_new_icon_summary)
        add(R.string.settings_credits_icon_foreground_title, R.string.settings_credits_icon_foreground_summary,
            "https://www.freepik.com/free-photos-vectors/technology")
        add(R.string.settings_credits_icon_background_title, R.string.settings_credits_icon_background_summary,
            "https://www.freepik.com/free-photos-vectors/background")
        add(R.string.settings_credits_thumbtack_icon_title, R.string.settings_credits_thumbtack_icon_summary,
            "https://www.flaticon.com/free-icon/tack-save-button_61845")
        add(R.string.settings_credits_best_rocket_icon_title, R.string.settings_credits_best_rocket_icon_summary,
            "https://www.flaticon.com/free-icon/spring-swing-rocket_2929322")
        add(R.string.settings_credits_material_icons_title, null, "https://material.io/resources/icons/")
        add(R.string.settings_credits_national_flags, R.string.settings_credits_national_flags_summary, "https://www.flaticon.com/packs/countrys-flags")
        add(R.string.settings_credits_ufo_capturing_animation_title, null, "https://lottiefiles.com/33858-ufo-capturing-animation")
        add(R.string.settings_credits_love_animation_title, null, "https://lottiefiles.com/52103-love")
        add(R.string.settings_credits_lock_screen_animation_title, null, "https://lottiefiles.com/69178-cool")
    }

    /** @param author the link is shown instead if there is none */
    private fun add(title: Int, author: Int?, link: String? = null) {
        preferenceScreen.addLink(getString(title), author?.let(::getString) ?: link, link)
    }
}
