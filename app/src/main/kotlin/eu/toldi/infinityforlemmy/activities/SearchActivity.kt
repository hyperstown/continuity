package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.view.KeyEvent
import android.view.MenuItem
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.IntentCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.adapters.SubredditAutocompleteRecyclerViewAdapter
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter
import eu.toldi.infinityforlemmy.composer.NameSearch
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivitySearchBinding
import eu.toldi.infinityforlemmy.databinding.ItemSearchChoiceBinding
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent
import eu.toldi.infinityforlemmy.recentsearchquery.RecentSearchQuery
import eu.toldi.infinityforlemmy.subreddit.SubredditData
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData
import eu.toldi.infinityforlemmy.user.UserData
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.TypedName
import eu.toldi.infinityforlemmy.utils.Utils
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named

/**
 * Takes what to search for, and where. It offers the latest searches at first, and then what the typed text can lead to.
 * Other screens have communities or people picked here.
 */
class SearchActivity : BaseActivity() {
    /** What another screen wants to have picked. */
    enum class Pick(val isForPeople: Boolean, val isForSeveral: Boolean) {
        COMMUNITY(false, false), COMMUNITIES(false, true), PERSON(true, false), PEOPLE(true, true)
    }

    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("nsfw_and_spoiler") lateinit var nsfwSettings: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject @field:Named("no_oauth") lateinit var clients: RetrofitHolder
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var executor: Executor

    private lateinit var page: ActivitySearchBinding
    private lateinit var suggestions: RecyclerView.Adapter<*>
    private lateinit var recent: ThingListAdapter<RecentSearchQuery>
    private var recentSearches = listOf<RecentSearchQuery>()
    /** Null if the user searches. */
    private var pick: Pick? = null
    // Where to search: in one community, in what one person wrote, or, without either, everywhere.
    private var community: String? = null
    private var person: String? = null
    private var personId = 0

    private val query get() = page.query.text.toString().trim()

    private val pickResult = registerForActivityResult(StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            answer(result.data)
        }
    }
    private val choosePlace = registerForActivityResult(StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            community = result.data?.let {
                IntentCompat.getParcelableExtra(it, SubredditSelectionActivity.EXTRA_RETURN_COMMUNITY_DATA, SubscribedSubredditData::class.java)
            }?.qualified_name
            person = null
            personId = 0
            showPlace()
        }
    }
    private val offerHelp = registerForActivityResult(StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            showResults(query)
        }
    }

    companion object {
        const val EXTRA_QUERY = "query"
        /** The community to search in, as name@host. */
        const val EXTRA_COMMUNITY_FULL_NAME = "community"
        /** The person whose posts and comments to search, as name@host. Needs their id on the current instance as well. */
        const val EXTRA_USER_FULL_NAME = "person"
        const val EXTRA_USER_ID = "person_id"
        private const val EXTRA_PICK = "pick"
        /** The full names of all that was picked. */
        const val RESULT_NAMES = "picked_names"
        /** The community that was picked, as [SubscribedSubredditData], if just one was asked for. */
        const val RESULT_COMMUNITY = "picked_community"

        /** Has something picked, see [RESULT_NAMES] and [RESULT_COMMUNITY]. */
        @JvmStatic
        fun pick(context: Context, what: Pick): Intent = Intent(context, SearchActivity::class.java).putExtra(EXTRA_PICK, what.name)

        fun picked(names: List<String>): Intent = Intent().putStringArrayListExtra(RESULT_NAMES, ArrayList(names))

        fun picked(community: SubredditData): Intent =
            picked(listOf(community.fullName)).putExtra(RESULT_COMMUNITY, SubscribedSubredditData(community))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        setImmersiveModeNotApplicableBelowAndroid16()
        super.onCreate(savedInstanceState)
        page = ActivitySearchBinding.inflate(layoutInflater)
        setContentView(page.root)
        EventBus.getDefault().register(this)
        applyCustomTheme()
        applyEdgeToEdgeInsets(page.root, page.toolbar, true)
        enableSwipeRightToGoBack()
        setSupportActionBar(page.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        pick = intent.getStringExtra(EXTRA_PICK)?.let(Pick::valueOf)
        val place = savedInstanceState ?: intent.extras
        community = place?.getString(EXTRA_COMMUNITY_FULL_NAME)
        person = place?.getString(EXTRA_USER_FULL_NAME)
        personId = place?.getInt(EXTRA_USER_ID) ?: 0
        page.place.isVisible = pick == null
        page.place.setOnClickListener {
            choosePlace.launch(Intent(this, SubredditSelectionActivity::class.java)
                .putExtra(SubredditSelectionActivity.EXTRA_EXTRA_CLEAR_SELECTION, true))
        }
        showPlace()

        val account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        page.query.setHint(when (pick?.isForPeople) {
            true -> R.string.search_only_users_hint
            false -> R.string.search_only_communities_hint
            null -> R.string.search
        })
        if (account == null) {
            page.query.imeOptions = page.query.imeOptions or EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        if (savedInstanceState == null) {
            page.query.setText(intent.getStringExtra(EXTRA_QUERY))
            page.query.setSelection(page.query.length())
        }
        page.query.setOnEditorActionListener { _, _, key ->
            if ((key == null || key.action == KeyEvent.ACTION_DOWN) && query.isNotEmpty()) {
                search(query)
            }
            true
        }
        page.clearQuery.setOnClickListener { page.query.text.clear() }

        listenToTyping(account)
        recent = ThingListAdapter(this, theme, theme.primaryTextColor, null, RecentSearches())
        page.forgetAll.setOnClickListener { askToForgetAll() }
        // Whoever is signed out leaves no traces, neither here nor in the keyboard.
        if (account != null && settings.getBoolean(SharedPreferencesUtils.ENABLE_SEARCH_HISTORY, true)) {
            database.recentSearchQueryDao().observe(account).observe(this) {
                recentSearches = it
                recent.show(it)
                showHelp()
            }
        }
        page.query.doAfterTextChanged { showHelp() }
        showHelp()
    }

    /** Suggests communities or people whose names begin like the text. */
    private fun listenToTyping(account: String?) {
        val token = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        if (pick?.isForPeople == true) {
            val people = ThingListAdapter(this, theme, theme.primaryTextColor, null, People())
            suggestions = people
            NameSearch.people(people::show).attach(page.query, clients, token)
        } else {
            val communities = SubredditAutocompleteRecyclerViewAdapter(this, theme) { community ->
                if (pick == null) leaveFor(ViewSubredditDetailActivity.intent(this, community.fullName)) else answer(picked(community))
            }
            suggestions = communities
            NameSearch.communities(SharedPreferencesUtils.isNsfwAllowed(settings, nsfwSettings, account), communities::setSubreddits)
                .attach(page.query, clients, token)
        }
    }

    private fun showPlace() {
        page.placeName.text = community ?: person ?: getString(R.string.all_communities)
    }

    private fun showHelp() {
        val isEmpty = query.isEmpty()
        page.clearQuery.isVisible = page.query.length() > 0
        page.recent.isVisible = isEmpty && recentSearches.isNotEmpty()
        val list = if (isEmpty) recent else suggestions
        if (page.list.adapter !== list) {
            page.list.adapter = list
        }
        showChoices()
    }

    /** What the text itself leads to, without a search. */
    private fun showChoices() {
        page.choices.removeAllViews()
        val name = TypedName.read(query)
        if (pick != null) {
            return
        } else if (isLink(query)) {
            addChoice(R.drawable.ic_open_link_24dp, getString(R.string.open_link)) { openLink(query) }
        } else if (name != null) {
            if (name.canBeCommunity && (name.hasHost || !name.canBePerson)) {
                addChoice(R.drawable.ic_subreddit_24dp, getString(R.string.go_to_named_community, name.fullName)) { openCommunity(name) }
            }
            if (name.canBePerson) {
                addChoice(R.drawable.ic_user_24dp, getString(R.string.go_to_named_user, name.fullName)) { openPerson(name) }
            }
        }
    }

    private fun addChoice(@DrawableRes icon: Int, text: String, onChosen: () -> Unit) {
        val row = ItemSearchChoiceBinding.inflate(layoutInflater, page.choices, true).root
        row.text = text
        row.setTextColor(theme.primaryTextColor)
        typeface?.let(row::setTypeface)
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(Utils.getTintedDrawable(this, icon, theme.primaryIconColor), null, null, null)
        row.setOnClickListener { onChosen() }
    }

    private fun isLink(text: String) = "://" in text

    private fun search(text: String) {
        val name = TypedName.read(text)
        val pick = pick
        if (pick != null) {
            pickResult.launch(SearchPickerActivity.intent(this, name?.name ?: text, pick))
        } else if (isLink(text)) {
            openLink(text)
        } else if (name?.isAddress == true) {
            if (name.canBeCommunity) openCommunity(name) else openPerson(name)
        } else if (text.equals("suicide", ignoreCase = true)
            && settings.getBoolean(SharedPreferencesUtils.SHOW_SUICIDE_PREVENTION_ACTIVITY, true)) {
            offerHelp.launch(Intent(this, SuicidePreventionActivity::class.java))
        } else {
            showResults(text)
        }
    }

    private fun openLink(link: String) = leaveFor(Intent(this, LinkResolverActivity::class.java).setData(Uri.parse(link)))

    private fun openCommunity(name: TypedName) = leaveFor(ViewSubredditDetailActivity.intent(this, name.fullName))

    private fun openPerson(name: TypedName) = leaveFor(ViewUserDetailActivity.intent(this, name.fullName))

    private fun showResults(text: String) = leaveFor(Intent(this, SearchResultActivity::class.java)
        .putExtra(SearchResultActivity.EXTRA_QUERY, text)
        .putExtra(EXTRA_COMMUNITY_FULL_NAME, community)
        .putExtra(EXTRA_USER_FULL_NAME, person)
        .putExtra(EXTRA_USER_ID, personId))

    private fun leaveFor(screen: Intent) {
        startActivity(screen)
        finish()
    }

    private fun answer(result: Intent?) {
        setResult(RESULT_OK, result)
        finish()
    }

    private fun askToForgetAll() {
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.confirm)
            .setMessage(R.string.confirm_delete_all_recent_searches)
            .setPositiveButton(R.string.yes) { _, _ -> forget(recentSearches, R.string.all_recent_searches_deleted) }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    private fun forget(searches: List<RecentSearchQuery>, @StringRes message: Int) {
        val dao = database.recentSearchQueryDao()
        executor.execute { dao.delete(searches) }
        applySnackBarTheme(Snackbar.make(page.root, message, Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) { executor.execute { dao.insert(searches) } }).show()
    }

    override fun onStart() {
        super.onStart()
        page.query.requestFocus()
        Utils.showKeyboard(this, Handler(mainLooper), page.query)
    }

    override fun onPause() {
        super.onPause()
        Utils.hideKeyboard(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_COMMUNITY_FULL_NAME, community)
        outState.putString(EXTRA_USER_FULL_NAME, person)
        outState.putInt(EXTRA_USER_ID, personId)
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }

    @Subscribe
    fun onAccountSwitched(@Suppress("UNUSED_PARAMETER") event: SwitchAccountEvent) = finish()

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        page.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(page.appbar, null, page.toolbar)
        page.query.setTextColor(theme.toolbarPrimaryTextAndIconColor)
        page.query.setHintTextColor(theme.toolbarSecondaryTextColor)
        page.clearQuery.setColorFilter(theme.toolbarPrimaryTextAndIconColor)
        page.placeLabel.setTextColor(theme.colorAccent)
        page.placeName.setTextColor(theme.primaryTextColor)
        page.recentLabel.setTextColor(theme.secondaryTextColor)
        page.forgetAll.setColorFilter(theme.primaryIconColor)
        typeface?.let { Utils.setFontToAllTextViews(page.root, it) }
    }

    private inner class RecentSearches : ThingListAdapter.Content<RecentSearchQuery>() {
        override fun getId(search: RecentSearchQuery): Any = search.searchQuery

        override fun getName(search: RecentSearchQuery): String = search.searchQuery

        override fun hasIcons() = false

        override fun getButtonIcon(search: RecentSearchQuery) = R.drawable.ic_delete_24dp

        override fun getButtonText(search: RecentSearchQuery) = R.string.delete

        override fun getButtonColor() = theme.primaryIconColor

        override fun onButton(search: RecentSearchQuery) = forget(listOf(search), R.string.recent_search_deleted)

        override fun onOpen(search: RecentSearchQuery?) {
            search?.let { search(it.searchQuery) }
        }
    }

    private inner class People : ThingListAdapter.Content<UserData>() {
        override fun getId(person: UserData): Any = person.id

        override fun getName(person: UserData): String = person.shownName

        override fun getDetail(person: UserData): String = person.fullName

        override fun getIconUrl(person: UserData): String? = person.iconUrl

        override fun getButtonIcon(person: UserData) = 0

        override fun onOpen(person: UserData?) {
            person?.let { answer(picked(listOf(it.fullName))) }
        }
    }
}
