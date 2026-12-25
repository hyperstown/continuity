package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.core.graphics.Insets
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.ViewModelProvider
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayoutMediator
import eu.toldi.infinityforlemmy.ActivityToolbarInterface
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityModerationBinding
import eu.toldi.infinityforlemmy.events.InboxCountEvent
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent
import eu.toldi.infinityforlemmy.fragments.ListPage
import eu.toldi.infinityforlemmy.fragments.ModerationListFragment
import eu.toldi.infinityforlemmy.inbox.InboxCount
import eu.toldi.infinityforlemmy.moderation.LogAction
import eu.toldi.infinityforlemmy.moderation.ModerationFilter
import eu.toldi.infinityforlemmy.moderation.ModerationList
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe

/** What waits for moderators, and what they have done. Lemmy lets everybody read the log, so it is there without an account, too. */
class ModerationActivity : BaseActivity(), ActivityToolbarInterface {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var inboxCount: InboxCount

    private lateinit var binding: ActivityModerationBinding
    private val lists by lazy(::findLists)
    private val filter by lazy { ViewModelProvider(this)[ModerationFilter::class.java] }

    companion object {
        // What the lists are about, unless it is the whole instance. The ids are those of the current instance.
        const val EXTRA_COMMUNITY = "community"
        const val EXTRA_PERSON = "person"
        /** Whether [EXTRA_ID] is that of a post or of a comment, see [eu.toldi.infinityforlemmy.moderation.ModeratedContent.kind]. */
        const val EXTRA_KIND = "kind"
        const val EXTRA_ID = "id"

        private const val EXTRA_NAME = "name"
        private const val EXTRA_LIST = "list"

        /**
         * Everything that the current account moderates, and the log of the instance.
         *
         * @param first what to show at first, or null for what waits for a decision
         */
        @JvmStatic
        @JvmOverloads
        fun intent(context: Context, first: ModerationList? = null): Intent =
            Intent(context, ModerationActivity::class.java).putExtra(EXTRA_LIST, first?.name)

        /** @param name the full name of the community */
        @JvmStatic
        fun forCommunity(context: Context, id: Int, name: String): Intent =
            intent(context).putExtra(EXTRA_COMMUNITY, id).putExtra(EXTRA_NAME, name)

        /**
         * What moderators have done with a person.
         *
         * @param name their full name
         */
        @JvmStatic
        fun forPerson(context: Context, id: Int, name: String): Intent = intent(context).putExtra(EXTRA_PERSON, id).putExtra(EXTRA_NAME, name)

        fun forContent(context: Context, kind: String, id: Int, first: ModerationList): Intent =
            intent(context, first).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_ID, id)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityModerationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyCustomTheme()
        enableSwipeRightToGoBack()
        if (isChangeStatusBarIconColor) {
            addOnOffsetChangedListener(binding.appbar)
        }
        drawBehindSystemBars(binding.root, false, ::applyInsets)
        setSupportActionBar(binding.toolbar)
        setToolbarGoToTop(binding.toolbar)
        setTitle(if (lists.size == 1) lists.first().title else R.string.moderation)
        supportActionBar?.subtitle = intent.getStringExtra(EXTRA_NAME)
        EventBus.getDefault().register(this)
        showPages(savedInstanceState == null)
        inboxCount.renew()
    }

    private fun findLists(): List<ModerationList> {
        val isAdmin = currentAccount.getBoolean(SharedPreferencesUtils.ACCOUNT_IS_ADMIN, false)
        return when {
            intent.hasExtra(EXTRA_KIND) -> listOf(ModerationList.LOG, ModerationList.VOTES)
            intent.hasExtra(EXTRA_PERSON) -> listOf(ModerationList.LOG)
            isAboutCommunity() -> {
                val community = intent.getStringExtra(EXTRA_NAME)
                ModerationList.listFor(SharedPreferencesUtils.isModerator(currentAccount, community), isAdmin, false)
            }
            else -> ModerationList.listFor(SharedPreferencesUtils.isModerator(currentAccount), isAdmin, true)
        }
    }

    private fun isAboutCommunity() = intent.hasExtra(EXTRA_COMMUNITY)

    private fun showPages(isNew: Boolean) {
        setPages(binding.pages)
        fixViewPager2Sensitivity(binding.pages)
        binding.pages.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount() = lists.size

            override fun createFragment(position: Int) = ModerationListFragment.newInstance(lists[position], intent.extras ?: Bundle())
        }
        TabLayoutMediator(binding.tabs, binding.pages) { tab, position ->
            Utils.setTitleWithCustomFontToTab(typeface, tab, describe(lists[position]))
        }.attach()
        binding.tabs.isVisible = lists.size > 1
        if (isNew) {
            val first = intent.getStringExtra(EXTRA_LIST)?.let(ModerationList::valueOf)
                ?: lists.firstOrNull { it.count(inboxCount.cases) > 0 && !isAboutCommunity() }
            binding.pages.setCurrentItem(lists.indexOf(first).coerceAtLeast(0), false)
        }
    }

    /** The title of a list, with how much in it waits for the user. Lemmy does not count that for each community. */
    private fun describe(list: ModerationList): String {
        val count = if (isAboutCommunity()) 0 else list.count(inboxCount.cases)
        return if (count > 0) getString(R.string.title_with_count, getString(list.title), count) else getString(list.title)
    }

    /** Keeps the views clear of the system's bars and the cutout. */
    private fun applyInsets(insets: Insets) {
        setMargins(binding.toolbar, insets.left, insets.top, insets.right, IGNORE_MARGIN)
        binding.tabs.setPadding(insets.left, 0, insets.right, 0)
        binding.pages.updatePadding(left = insets.left, right = insets.right)
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, binding.collapsingToolbar, binding.toolbar)
        applyTabLayoutTheme(binding.tabs)
    }

    // Pages

    /** The list in front, or null while it is not there. */
    private val page get() = supportFragmentManager.findFragmentByTag("f" + binding.pages.currentItem) as ListPage?

    override fun onPageSelected(position: Int) {
        super.onPageSelected(position)
        invalidateOptionsMenu()
    }

    override fun onLongPress() {
        page?.goBackToTop()
    }

    // The menu

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.moderation, menu)
        val list = lists[binding.pages.currentItem]
        menu.findItem(R.id.action_unresolved_only).setVisible(list.hasCases).isChecked = !filter.hasDecided
        menu.findItem(R.id.action_filter_log).isVisible = list == ModerationList.LOG
        applyMenuItemTheme(menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            R.id.action_refresh -> page?.refresh()
            R.id.action_filter_log -> chooseAction()
            R.id.action_unresolved_only -> {
                item.isChecked = !item.isChecked
                filter.hasDecided = !item.isChecked
                refreshLists()
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun chooseAction() {
        // The first text stands for all of them.
        val chosen = filter.action?.let { it.ordinal + 1 } ?: 0
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.mod_filter_action)
            .setSingleChoiceItems(R.array.mod_action_labels, chosen) { dialog, which ->
                dialog.dismiss()
                filter.action = LogAction.values().getOrNull(which - 1)
                refreshLists()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Loads those that are there already. The others will ask the filter, too. */
    private fun refreshLists() = supportFragmentManager.fragments.filterIsInstance<ListPage>().forEach(ListPage::refresh)

    // Events

    @Subscribe
    fun onCountChanged(event: InboxCountEvent) = lists.forEachIndexed { position, list ->
        binding.tabs.getTabAt(position)?.let { Utils.setTitleWithCustomFontToTab(typeface, it, describe(list)) }
    }

    @Subscribe
    fun onAccountSwitched(event: SwitchAccountEvent) = finish()

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }
}
