package eu.toldi.infinityforlemmy.settings

import android.content.SharedPreferences
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.preference.PreferenceScreen
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.user.NameKind
import eu.toldi.infinityforlemmy.user.NamePlace
import eu.toldi.infinityforlemmy.user.NameSettings
import eu.toldi.infinityforlemmy.user.NameStyle
import eu.toldi.infinityforlemmy.user.NamedInstances
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import javax.inject.Inject
import javax.inject.Named

/** How communities and people are named, with examples that change along. */
class NamePreferenceFragment : CustomFontPreferenceFragmentCompat() {
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences

    private lateinit var examples: NameExamples

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        (requireActivity().application as Infinity).appComponent.inject(this)
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            val account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
            examples = NameExamples(context, account)
            addPreference(examples)
            addSwitch(R.string.names_color_instances, NameSettings.COLORS_INSTANCES, false) { examples.update() }

            addHeading(R.string.communities)
            addFormat(NameKind.COMMUNITY, R.string.names_communities, R.string.names_community_instances, account)
            addSwitch(R.string.settings_mark_followed_communities, SharedPreferencesUtils.MARK_FOLLOWED_COMMUNITIES, false) { examples.update() }
                .setSummary(R.string.settings_mark_followed_communities_summary)

            addHeading(R.string.users)
            addFormat(NameKind.PERSON, R.string.names_users, R.string.names_user_instances, account)
            addSwitch(R.string.settings_mark_new_accounts, SharedPreferencesUtils.MARK_NEW_ACCOUNTS, true) { examples.update() }
                .setSummary(R.string.settings_mark_new_accounts_summary)
            addSwitch(R.string.show_user_tags, SharedPreferencesUtils.DISPLAY_USER_TAGS, true)
        }
    }

    private fun PreferenceScreen.addFormat(kind: NameKind, @StringRes style: Int, @StringRes instances: Int, account: String?) {
        val settings = preferenceManager.sharedPreferences!!
        fun read() = NameSettings.read(settings, account, NamePlace.LIST).getFormat(kind)
        addChoice(style, NameStyle.values().toList(), { getString(kind.getTitle(it)) }, { read().style }) {
            kind.choose(settings, it)
            examples.update()
        }
        addChoice(instances, NamedInstances.values().toList(), { getString(it.title) }, { read().instances }) {
            kind.choose(settings, it)
            examples.update()
        }
    }
}
