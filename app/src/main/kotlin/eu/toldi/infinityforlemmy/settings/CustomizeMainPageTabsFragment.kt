package eu.toldi.infinityforlemmy.settings

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.preference.Preference
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.activities.GroupSelectionActivity
import eu.toldi.infinityforlemmy.activities.SearchActivity
import eu.toldi.infinityforlemmy.activities.SubredditSelectionActivity
import eu.toldi.infinityforlemmy.customviews.CustomFontEditTextPreference
import eu.toldi.infinityforlemmy.customviews.CustomFontPreference
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.groups.CommunityGroup
import eu.toldi.infinityforlemmy.navigation.HomeTabKind
import eu.toldi.infinityforlemmy.navigation.HomeTabSettings
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import javax.inject.Inject
import javax.inject.Named

/** Which tabs the main page has. */
class CustomizeMainPageTabsFragment : CustomFontPreferenceFragmentCompat() {
    @Inject
    @field:Named("main_activity_tabs")
    lateinit var preferences: SharedPreferences

    @Inject
    @field:Named("current_account")
    lateinit var currentAccount: SharedPreferences

    @Inject
    lateinit var database: RedditDataRoomDatabase

    private lateinit var settings: HomeTabSettings
    private lateinit var tabs: List<Tab>
    private var groups: List<CommunityGroup>? = null
    private val pickers = List(HomeTabSettings.MAX_COUNT) { position ->
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result -> result.data?.let { tabs[position].onPicked(it) } }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        (requireActivity().application as Infinity).appComponent.inject(this)
        preferenceManager.sharedPreferencesName = SharedPreferencesUtils.MAIN_PAGE_TABS_SHARED_PREFERENCES_FILE
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
        val accountName = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        settings = HomeTabSettings(preferences, accountName)

        preferenceScreen.addChoice(R.string.settings_tab_count, List(HomeTabSettings.MAX_COUNT) { it + 1 }, Int::toString, settings::count) {
            settings.count = it
            tabs.forEach(Tab::update)
        }
        preferenceScreen.addSwitch(R.string.settings_show_tab_names, settings.showNamesKey, true)
        tabs = List(HomeTabSettings.MAX_COUNT) { Tab(it) }

        preferenceScreen.addHeading(R.string.settings_more_tabs_summary)
        preferenceScreen.addInfo(R.string.settings_more_tabs_info_summary)
        preferenceScreen.addSwitch(R.string.settings_more_tabs_show_favorite_multireddits_title, settings.showFavoriteGroupsKey, false)
        preferenceScreen.addSwitch(R.string.settings_more_tabs_show_multireddits_title, settings.showGroupsKey, false)
        preferenceScreen.addSwitch(R.string.settings_more_tabs_show_favorite_subscribed_communities_title, settings.showFavoriteCommunitiesKey, false)
        preferenceScreen.addSwitch(R.string.settings_more_tabs_show_subscribed_communities_title, settings.showCommunitiesKey, false)

        tabs.forEach(Tab::update)
        database.communityGroupDao().observeAll(accountName ?: "-", "").observe(this) {
            groups = it
            tabs.forEach(Tab::update)
        }
    }

    /** The lines about a tab. */
    private inner class Tab(private val position: Int) {
        private val tab = settings.chosen[position]
        private val heading = preferenceScreen.addHeading(HEADINGS[position])
        private val title = CustomFontEditTextPreference(requireContext()).apply {
            key = tab.titleKey
            setTitle(R.string.settings_tab_title)
            setDialogTitle(R.string.settings_tab_title)
            setOnBindEditTextListener {
                it.isSingleLine = true
                it.hint = tab.describe(context, groups)
            }
        }.also(preferenceScreen::addPreference)
        private val kind = preferenceScreen.addChoice(
            R.string.settings_tab_post_type, settings.kinds, { kind: HomeTabKind -> getString(kind.title) }, tab::kind) {
            tab.kind = it
            update()
            if (it.needsName && tab.name.isEmpty()) {
                pick()
            }
        }
        private val name = CustomFontPreference(requireContext()).apply {
            setOnPreferenceClickListener {
                pick()
                true
            }
        }.also(preferenceScreen::addPreference)
        private val titleSummary = Preference.SummaryProvider<Preference> { tab.getTitle(requireContext(), groups) }

        fun update() {
            val isUsed = position < settings.count
            listOf(heading, title, kind).forEach { it.isVisible = isUsed }
            // Setting it again draws the line again.
            title.summaryProvider = titleSummary
            name.isVisible = isUsed && tab.kind.needsName
            name.setTitle(tab.kind.title)
            name.summary = when {
                tab.name.isEmpty() -> getString(R.string.settings_tab_nothing_chosen)
                tab.kind == HomeTabKind.GROUP -> tab.describe(requireContext(), groups)
                else -> tab.name
            }
        }

        private fun pick() {
            val context = requireContext()
            pickers[position].launch(when (tab.kind) {
                HomeTabKind.COMMUNITY -> Intent(context, SubredditSelectionActivity::class.java)
                HomeTabKind.GROUP -> Intent(context, GroupSelectionActivity::class.java)
                else -> Intent(context, SearchActivity::class.java).putExtra(SearchActivity.EXTRA_SEARCH_ONLY_USERS, true)
            })
        }

        fun onPicked(result: Intent) {
            tab.name = when (tab.kind) {
                HomeTabKind.COMMUNITY -> IntentCompat.getParcelableExtra(result,
                    SubredditSelectionActivity.EXTRA_RETURN_COMMUNITY_DATA, SubscribedSubredditData::class.java)?.qualified_name
                HomeTabKind.GROUP -> result.getStringExtra(GroupSelectionActivity.EXTRA_RETURN_ID)
                else -> result.getStringExtra(SearchActivity.EXTRA_RETURN_USER_HANDLE)
            } ?: return
            update()
        }
    }

    private companion object {
        val HEADINGS = listOf(R.string.settings_tab_1_summary, R.string.settings_tab_2_summary, R.string.settings_tab_3_summary)
    }
}
