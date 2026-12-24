package eu.toldi.infinityforlemmy.settings

import android.content.SharedPreferences
import android.os.Bundle
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import javax.inject.Inject
import javax.inject.Named

/** Which posts count as read, and what happens to them. Every account has settings of its own. */
class PostHistoryPreferenceFragment : CustomFontPreferenceFragmentCompat() {
    @Inject
    @field:Named("current_account")
    lateinit var currentAccount: SharedPreferences

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        (requireActivity().application as Infinity).appComponent.inject(this)
        preferenceManager.sharedPreferencesName = SharedPreferencesUtils.POST_HISTORY_SHARED_PREFERENCES_FILE
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
        val account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        if (account == null) {
            preferenceScreen.addInfo(R.string.only_for_logged_in_user)
            return
        }
        preferenceScreen.addSwitch(R.string.settings_mark_posts_as_read_title, account + SharedPreferencesUtils.MARK_POSTS_AS_READ_BASE, true)
        preferenceScreen.addSwitch(R.string.settings_mark_posts_as_read_after_voting_title,
            account + SharedPreferencesUtils.MARK_POSTS_AS_READ_AFTER_VOTING_BASE, false)
        preferenceScreen.addSwitch(R.string.settings_mark_posts_as_read_on_scroll_title,
            account + SharedPreferencesUtils.MARK_POSTS_AS_READ_ON_SCROLL_BASE, false)
        val hiding = preferenceScreen.addSwitch(R.string.settings_hide_read_posts_automatically_title,
            account + SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_BASE, false)
        hiding.setSummary(R.string.settings_hide_read_posts_automatically_summary)
        for ((title, key) in listOf(
            R.string.settings_hide_read_posts_automatically_in_communities_title to
                SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_IN_COMMUNITIES_BASE,
            R.string.settings_hide_read_posts_automatically_in_users_title to SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_IN_USERS_BASE,
            R.string.settings_hide_read_posts_automatically_in_search_title to SharedPreferencesUtils.HIDE_READ_POSTS_AUTOMATICALLY_IN_SEARCH_BASE,
            R.string.settings_dont_hide_saved_read_posts_automatically to SharedPreferencesUtils.DONT_HIDE_SAVED_READ_POSTS,
            R.string.settings_dont_hide_your_own_read_posts_automatically to SharedPreferencesUtils.DONT_HIDE_OWN_READ_POSTS
        )) {
            preferenceScreen.addSwitch(title, account + key, false).dependency = hiding.key
        }
    }
}
