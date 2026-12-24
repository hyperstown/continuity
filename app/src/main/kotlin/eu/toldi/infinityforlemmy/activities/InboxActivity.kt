package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.annotation.StringRes
import androidx.core.graphics.Insets
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.google.android.material.tabs.TabLayoutMediator
import eu.toldi.infinityforlemmy.ActivityToolbarInterface
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RecyclerViewContentScrollingInterface
import eu.toldi.infinityforlemmy.account.AccountGate
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityInboxBinding
import eu.toldi.infinityforlemmy.events.SwitchAccountEvent
import eu.toldi.infinityforlemmy.fragments.ConversationsFragment
import eu.toldi.infinityforlemmy.fragments.InboxFragment
import eu.toldi.infinityforlemmy.fragments.ListPage
import eu.toldi.infinityforlemmy.inbox.InboxKind
import eu.toldi.infinityforlemmy.inbox.ReadMarker
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe

/** What the current account has got: replies, mentions and private messages. */
class InboxActivity : BaseActivity(), ActivityToolbarInterface, RecyclerViewContentScrollingInterface {
    /** @property kind what is on the page, or null for everything */
    private enum class Tab(@StringRes val title: Int, val kind: InboxKind?) {
        ALL(R.string.inbox_all, null),
        REPLIES(R.string.replies, InboxKind.REPLY),
        MENTIONS(R.string.mentions, InboxKind.MENTION),
        MESSAGES(R.string.messages, InboxKind.MESSAGE);

        fun createPage(): Fragment = when (kind) {
            null -> InboxFragment.newInstance(*InboxKind.values())
            InboxKind.MESSAGE -> ConversationsFragment()
            else -> InboxFragment.newInstance(kind)
        }
    }

    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private lateinit var binding: ActivityInboxBinding
    private val marker by lazy { ReadMarker(this) }

    companion object {
        private const val EXTRA_KIND = "kind"

        /** @param kind what to show at first, or null for everything */
        @JvmStatic
        @JvmOverloads
        fun intent(context: Context, kind: InboxKind? = null): Intent =
            Intent(context, InboxActivity::class.java).putExtra(EXTRA_KIND, kind?.name)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityInboxBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyCustomTheme()
        enableSwipeRightToGoBack()
        if (isChangeStatusBarIconColor) {
            addOnOffsetChangedListener(binding.appbar)
        }
        drawBehindSystemBars(binding.root, false, ::applyInsets)
        setSupportActionBar(binding.toolbar)
        setToolbarGoToTop(binding.toolbar)
        EventBus.getDefault().register(this)
        AccountGate.of(this).pass(this) { showPages(savedInstanceState == null) }
    }

    private fun showPages(isNew: Boolean) {
        setPages(binding.pages)
        fixViewPager2Sensitivity(binding.pages)
        binding.pages.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount() = Tab.values().size

            override fun createFragment(position: Int) = Tab.values()[position].createPage()
        }
        TabLayoutMediator(binding.tabs, binding.pages) { tab, position ->
            Utils.setTitleWithCustomFontToTab(typeface, tab, getString(Tab.values()[position].title))
        }.attach()
        val kind = intent.getStringExtra(EXTRA_KIND)
        if (isNew && kind != null) {
            binding.pages.setCurrentItem(Tab.values().indexOfFirst { it.kind?.name == kind }, false)
        }
        binding.fab.setOnClickListener { startActivity(ComposeMessageActivity.create(this, null)) }
    }

    /** Keeps the views clear of the system's bars and the cutout. */
    private fun applyInsets(insets: Insets) {
        setMargins(binding.toolbar, insets.left, insets.top, insets.right, IGNORE_MARGIN)
        binding.tabs.setPadding(insets.left, 0, insets.right, 0)
        binding.pages.updatePadding(left = insets.left, right = insets.right)
        val margin = resources.getDimensionPixelSize(R.dimen.fab_margin)
        setMargins(binding.fab, IGNORE_MARGIN, IGNORE_MARGIN, margin + insets.right, margin + insets.bottom)
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, binding.collapsingToolbar, binding.toolbar)
        applyTabLayoutTheme(binding.tabs)
        applyFABTheme(binding.fab, settings.getBoolean(SharedPreferencesUtils.USE_CIRCULAR_FAB, false))
    }

    // Pages

    /** The lists that are there so far. */
    private val lists get() = supportFragmentManager.fragments.filterIsInstance<ListPage>()

    /** The list in front, or null while it is not there. */
    private val list get() = supportFragmentManager.findFragmentByTag("f" + binding.pages.currentItem) as ListPage?

    override fun onPageSelected(position: Int) {
        super.onPageSelected(position)
        binding.fab.show()
    }

    override fun contentScrollUp() = binding.fab.show()

    override fun contentScrollDown() = binding.fab.hide()

    override fun onLongPress() {
        list?.goBackToTop()
    }

    // The menu

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.inbox, menu)
        menu.findItem(R.id.action_unread_only).isChecked = settings.getBoolean(SharedPreferencesUtils.INBOX_UNREAD_ONLY, false)
        menu.findItem(R.id.action_moderation).isVisible = SharedPreferencesUtils.isModerator(currentAccount)
        applyMenuItemTheme(menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            R.id.action_refresh -> list?.refresh()
            R.id.action_read_all -> marker.markAll { lists.forEach(ListPage::refresh) }
            R.id.action_unread_only -> {
                item.isChecked = !item.isChecked
                settings.edit().putBoolean(SharedPreferencesUtils.INBOX_UNREAD_ONLY, item.isChecked).apply()
                lists.forEach(ListPage::refresh)
            }
            R.id.action_moderation -> startActivity(Intent(this, ModerationActivity::class.java))
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    // Events

    @Subscribe
    fun onAccountSwitched(event: SwitchAccountEvent) {
        if (event.source !== AccountGate.of(this)) {
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }
}
