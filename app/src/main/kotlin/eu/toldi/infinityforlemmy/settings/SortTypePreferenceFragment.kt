package eu.toldi.infinityforlemmy.settings

import android.os.Bundle
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.SortType.Type
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.post.PostFeed

/** The order of lists that the user has not sorted yet, and whether the app remembers theirs. */
class SortTypePreferenceFragment : CustomFontPreferenceFragmentCompat() {
    private val types = Type.values().filter { it != Type.TOP }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.sort_type_preferences, rootKey)
        // The website has the same order for communities as for the main page. The app always had one of its own.
        addDefault(R.string.settings_community_default_sort_type_title, PostFeed.Kind.COMMUNITY, listOf(null) + types)
        addDefault(R.string.settings_user_default_sort_type_title, PostFeed.Kind.PERSON, types)
    }

    /** @param choices null stands for what the account has chosen on its instance */
    private fun addDefault(@StringRes title: Int, kind: PostFeed.Kind, choices: List<Type?>) {
        val settings = preferenceManager.sharedPreferences!!
        preferenceScreen.addChoice(title, choices, { it?.describe(requireContext()) ?: getString(R.string.sort_type_of_account) },
            { PostFeed.readDefaultSort(kind, settings) }, { PostFeed.saveDefaultSort(kind, settings, it) })
    }
}
