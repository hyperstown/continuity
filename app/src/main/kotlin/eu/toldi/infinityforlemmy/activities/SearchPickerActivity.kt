package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import eu.toldi.infinityforlemmy.ActivityToolbarInterface
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivitySearchPickerBinding
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent
import eu.toldi.infinityforlemmy.fragments.ListingFragment
import eu.toldi.infinityforlemmy.fragments.SubredditListingFragment
import eu.toldi.infinityforlemmy.fragments.UserListingFragment
import eu.toldi.infinityforlemmy.subreddit.SubredditData
import eu.toldi.infinityforlemmy.user.UserData
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import javax.inject.Inject
import javax.inject.Named

/** The communities or people that a search found, to pick one or several of them. */
class SearchPickerActivity : BaseActivity(), ActivityToolbarInterface {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private lateinit var page: ActivitySearchPickerBinding
    private lateinit var pick: SearchActivity.Pick
    private val results get() = supportFragmentManager.findFragmentById(R.id.results) as ListingFragment<*>?

    companion object {
        private const val EXTRA_QUERY = "query"
        private const val EXTRA_PICK = "pick"

        /** Answers like [SearchActivity.pick]. */
        fun intent(context: Context, query: String, pick: SearchActivity.Pick): Intent =
            Intent(context, SearchPickerActivity::class.java).putExtra(EXTRA_QUERY, query).putExtra(EXTRA_PICK, pick.name)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        page = ActivitySearchPickerBinding.inflate(layoutInflater)
        setContentView(page.root)
        EventBus.getDefault().register(this)
        applyCustomTheme()
        enableSwipeRightToGoBack()
        if (isChangeStatusBarIconColor) {
            addOnOffsetChangedListener(page.appbar)
        }
        drawBehindSystemBars(page.root, false) { insets ->
            setMargins(page.toolbar, insets.left, insets.top, insets.right, IGNORE_MARGIN)
            page.results.setPadding(insets.left, 0, insets.right, insets.bottom)
        }
        setSupportActionBar(page.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setToolbarGoToTop(page.toolbar)

        pick = SearchActivity.Pick.valueOf(intent.getStringExtra(EXTRA_PICK)!!)
        val query = intent.getStringExtra(EXTRA_QUERY)
        title = query
        if (savedInstanceState == null) {
            val list = if (pick.isForPeople) UserListingFragment() else SubredditListingFragment()
            list.arguments = Bundle().apply {
                putString(UserListingFragment.EXTRA_QUERY, query)
                putBoolean(UserListingFragment.EXTRA_IS_MULTI_SELECTION, pick.isForSeveral)
            }
            supportFragmentManager.beginTransaction().replace(R.id.results, list).commit()
        }
    }

    fun pick(person: UserData) = answer(SearchActivity.picked(listOf(person.fullName)))

    fun pick(community: SubredditData) = answer(SearchActivity.picked(community))

    private fun answer(result: Intent) {
        setResult(RESULT_OK, result)
        finish()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (pick.isForSeveral) {
            menuInflater.inflate(R.menu.pick, menu)
            applyMenuItemTheme(menu)
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            R.id.action_pick -> when (val list = results) {
                is UserListingFragment -> answer(SearchActivity.picked(list.selectedUsernames))
                is SubredditListingFragment -> answer(SearchActivity.picked(list.selectedSubredditNames))
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun onLongPress() {
        results?.goBackToTop()
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }

    @Subscribe
    fun onAccountSwitched(@Suppress("UNUSED_PARAMETER") event: SwitchAccountEvent) = finish()

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        page.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(page.appbar, null, page.toolbar)
    }
}
