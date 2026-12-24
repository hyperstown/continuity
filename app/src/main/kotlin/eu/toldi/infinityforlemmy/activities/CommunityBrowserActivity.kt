package eu.toldi.infinityforlemmy.activities

import android.content.SharedPreferences
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.SortType
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityCommunityBrowserBinding
import eu.toldi.infinityforlemmy.fragments.SubredditListingFragment
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named

/** Browses the communities an instance knows, like the Communities page of Lemmy's web interface. */
class CommunityBrowserActivity : BaseActivity() {
    @Inject @field:Named("current_account") lateinit var account: SharedPreferences
    @Inject @field:Named("default") lateinit var prefs: SharedPreferences
    @Inject lateinit var colors: CustomThemeWrapper
    private lateinit var binding: ActivityCommunityBrowserBinding

    companion object {
        private val LISTINGS = listOf("Local", "All", "Subscribed")
        private val SORTS = listOf(SortType.Type.ACTIVE, SortType.Type.HOT, SortType.Type.NEW, SortType.Type.TOP_MONTH,
            SortType.Type.TOP_ALL)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityCommunityBrowserBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.community_browser)
        applyCustomTheme()

        val isSignedIn = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null) != null
        val listings = resources.getStringArray(R.array.community_browser_listings).take(if (isSignedIn) 3 else 2)
        binding.listing.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listings)
        binding.sort.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            resources.getStringArray(R.array.community_browser_sorts))
        val changed = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = showCommunities()
        }
        binding.listing.onItemSelectedListener = changed
        binding.sort.onItemSelectedListener = changed
    }

    private fun showCommunities() {
        if (supportFragmentManager.isStateSaved) return
        val listing = LISTINGS[binding.listing.selectedItemPosition]
        val sort = SORTS[binding.sort.selectedItemPosition]
        val shown = supportFragmentManager.findFragmentById(R.id.communities) as SubredditListingFragment?
        if (shown == null || shown.requireArguments().getString(SubredditListingFragment.EXTRA_LISTING) != listing) {
            val fragment = SubredditListingFragment()
            fragment.arguments = Bundle().apply {
                putString(SubredditListingFragment.EXTRA_LISTING, listing)
                putString(SubredditListingFragment.EXTRA_LISTING_SORT, sort.value)
            }
            supportFragmentManager.beginTransaction().replace(R.id.communities, fragment).commitNow()
        } else if (shown.sortType?.type != sort) {
            shown.sortTypeSelected(SortType(sort))
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences() = prefs
    override fun getCustomThemeWrapper() = colors
    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(colors.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        if (typeface != null) Utils.setFontToAllTextViews(binding.root, typeface)
    }
}
