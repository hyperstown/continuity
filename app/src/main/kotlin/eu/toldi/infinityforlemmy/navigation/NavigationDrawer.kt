package eu.toldi.infinityforlemmy.navigation

import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.Toolbar
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.Insets
import androidx.core.view.updateLayoutParams
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.Account
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.activities.BlockedThingListingActivity
import eu.toldi.infinityforlemmy.activities.InstanceInfoActivity
import eu.toldi.infinityforlemmy.activities.ModerationActivity
import eu.toldi.infinityforlemmy.activities.SettingsActivity
import eu.toldi.infinityforlemmy.activities.UploadedMediaActivity
import eu.toldi.infinityforlemmy.activities.ViewSubredditDetailActivity
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customviews.LinearLayoutManagerBugFixed
import eu.toldi.infinityforlemmy.databinding.ActivityMainBinding
import eu.toldi.infinityforlemmy.databinding.ItemDrawerHeaderBinding
import eu.toldi.infinityforlemmy.events.ChangeNSFWEvent
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData
import eu.toldi.infinityforlemmy.user.NamePlace
import eu.toldi.infinityforlemmy.user.NameSettings
import eu.toldi.infinityforlemmy.utils.DeviceLock
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import org.greenrobot.eventbus.EventBus

/**
 * The drawer of the main page: the current account and what belongs to it, a few settings, and the communities. A tap on
 * the account shows the other accounts instead.
 */
class NavigationDrawer(
    private val activity: BaseActivity,
    private val views: ActivityMainBinding,
    private val theme: CustomThemeWrapper,
    private val settings: SharedPreferences,
    private val nsfwSettings: SharedPreferences,
    private val drawerSettings: SharedPreferences,
    private val securitySettings: SharedPreferences,
    /** The full name of the current account; null when signed out. */
    private val accountName: String?,
    private val listener: Listener
) {
    interface Listener : FeedActionListener {
        /** To let the user choose the instance to read without an account. */
        fun changeInstance()

        fun addAccount()

        fun switchTo(account: Account)

        /** @param signOut whether to forget the current account, too */
        fun leaveAccount(signOut: Boolean)
    }

    private inner class Section(@StringRes title: Int, private val foldingKey: String?, private val list: () -> List<DrawerEntry>) {
        val adapter = DrawerSection(activity, theme, title)

        fun update() = adapter.show(list(), foldingKey != null && drawerSettings.getBoolean(foldingKey, false))
    }

    private var isChoosingAccount = false
    private var inboxCount = 0
    private var openCases: Int? = null
    private var account: Account? = null
    private var otherAccounts = emptyList<Account>()
    private var communities = emptyList<SubscribedSubredditData>()
    private val header = Header()
    private val statusBarCover = StatusBarCover()
    private val sections = listOf(
        Section(0, null) { if (isChoosingAccount) listAccounts() else emptyList() },
        Section(R.string.label_account, SharedPreferencesUtils.COLLAPSE_ACCOUNT_SECTION) { unlessChoosing(::listPages) },
        Section(R.string.label_reddit, SharedPreferencesUtils.COLLAPSE_REDDIT_SECTION) { unlessChoosing(::listAboutInstance) },
        Section(R.string.label_preferences, SharedPreferencesUtils.COLLAPSE_PREFERENCES_SECTION) { unlessChoosing(::listSettings) },
        Section(R.string.favorites, SharedPreferencesUtils.COLLAPSE_FAVORITE_SUBREDDITS_SECTION) {
            unlessChoosing { list(communities.filter { it.isFavorite }, SharedPreferencesUtils.HIDE_FAVORITE_SUBREDDITS_SECTION) }
        },
        Section(R.string.subscriptions, SharedPreferencesUtils.COLLAPSE_SUBSCRIBED_SUBREDDITS_SECTION) {
            unlessChoosing { list(communities, SharedPreferencesUtils.HIDE_SUBSCRIBED_SUBREDDITS_SECTIONS) }
        }
    )

    /** Whether the user sees it. */
    val isOpen get() = views.drawerLayout.isOpen

    init {
        val toggle = ActionBarDrawerToggle(activity, views.drawerLayout, activity.findViewById<Toolbar>(R.id.toolbar),
            R.string.navigation_drawer_open, R.string.navigation_drawer_close)
        toggle.drawerArrowDrawable.color = theme.toolbarPrimaryTextAndIconColor
        toggle.syncState()
        views.drawerLayout.addDrawerListener(toggle)
        views.drawerLayout.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerClosed(drawerView: View) = chooseAccount(false)
        })
        views.navigationView.setBackgroundColor(theme.backgroundColor)
        views.navDrawerRecyclerView.layoutManager = LinearLayoutManagerBugFixed(activity)
        views.navDrawerRecyclerView.adapter = ConcatAdapter(listOf(header) + sections.map { it.adapter })
        views.navDrawerRecyclerView.addItemDecoration(statusBarCover)
    }

    fun open() = views.drawerLayout.open()

    fun close() = views.drawerLayout.close()

    /**
     * Shows what the settings say now.
     *
     * @param openCases how much waits for the user as a moderator, or null if they are none
     */
    fun update(inboxCount: Int, openCases: Int?) {
        this.inboxCount = inboxCount
        this.openCases = openCases
        update()
    }

    fun showAccount(account: Account?) {
        this.account = account
        header.notifyItemChanged(0)
    }

    fun showOtherAccounts(accounts: List<Account>) {
        otherAccounts = accounts
        update()
    }

    fun showCommunities(communities: List<SubscribedSubredditData>) {
        this.communities = communities
        update()
    }

    /** Keeps the entries clear of the system's bars and the cutout. */
    fun applyInsets(insets: Insets) {
        views.navigationView.setPadding(insets.left, 0, 0, 0)
        views.navDrawerRecyclerView.setPadding(0, 0, 0, insets.bottom)
        statusBarCover.height = insets.top
    }

    private fun update() {
        header.notifyItemChanged(0)
        sections.forEach { it.update() }
    }

    private fun chooseAccount(isChoosing: Boolean) {
        if (isChoosing != isChoosingAccount) {
            isChoosingAccount = isChoosing
            update()
        }
    }

    // The entries

    private fun unlessChoosing(list: () -> List<DrawerEntry>) = if (isChoosingAccount) emptyList() else list()

    /** An entry that closes the drawer. */
    private fun entry(@StringRes title: Int, icon: Int, open: () -> Unit) = entry(activity.getString(title), icon, open)

    private fun entry(text: String, icon: Int, open: () -> Unit) = DrawerEntry(text, icon) {
        open()
        close()
    }

    private fun listAccounts(): List<DrawerEntry> {
        val accounts = otherAccounts.map { DrawerEntry(it.accountName, 0, it.profileImageUrl) { listener.switchTo(it) } }
        val ways = mutableListOf(entry(R.string.add_account, R.drawable.ic_outline_add_circle_outline_24dp, listener::addAccount))
        if (accountName != null) {
            ways += entry(R.string.anonymous_account, R.drawable.ic_anonymous_24dp) { listener.leaveAccount(false) }
            ways += entry(R.string.log_out, R.drawable.ic_log_out_24dp) { listener.leaveAccount(true) }
        }
        return accounts + ways
    }

    private fun listPages(): List<DrawerEntry> {
        val pages = (if (accountName == null) PAGES_WITHOUT_ACCOUNT else PAGES).map { page ->
            entry(describe(page.title, if (page == FeedAction.INBOX) inboxCount else 0), page.icon) { listener.run(page) }
        }
        if (accountName == null) {
            return pages
        }
        val moderation = openCases?.let { cases ->
            entry(describe(R.string.moderation, cases), R.drawable.ic_verified_user_24dp) { start(ModerationActivity::class.java) }
        }
        val uploads = entry(R.string.uploads, R.drawable.ic_image_24dp) { start(UploadedMediaActivity::class.java) }
        val position = PAGES.indexOf(FeedAction.INBOX) + 1
        return pages.take(position) + listOfNotNull(moderation) + pages.drop(position) + uploads
    }

    /** @param count how much waits for the user there */
    private fun describe(@StringRes title: Int, count: Int): String {
        val text = activity.getString(title)
        return if (count > 0) activity.getString(R.string.title_with_count, text, count) else text
    }

    private fun listAboutInstance() = listOf(
        entry(R.string.instance_info, R.drawable.ic_baseline_info_24) { start(InstanceInfoActivity::class.java) },
        if (accountName == null) {
            entry(R.string.anonymous_account_instance, R.drawable.ic_account_circle_24dp, listener::changeInstance)
        } else {
            entry(R.string.blocks, R.drawable.ic_block_24dp) { start(BlockedThingListingActivity::class.java) }
        }
    )

    private fun listSettings(): List<DrawerEntry> {
        val isDark = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val isNsfwAllowed = SharedPreferencesUtils.isNsfwAllowed(settings, nsfwSettings, accountName)
        return listOfNotNull(
            if (isDark) entry(R.string.light_theme, R.drawable.ic_light_theme_24dp) { useDarkTheme(false) }
            else entry(R.string.dark_theme, R.drawable.ic_dark_theme_24dp) { useDarkTheme(true) },
            when {
                settings.getBoolean(SharedPreferencesUtils.DISABLE_NSFW_FOREVER, false) -> null
                isNsfwAllowed -> entry(R.string.disable_nsfw, R.drawable.ic_nsfw_off_24dp) { allowNsfw(false) }
                else -> entry(R.string.enable_nsfw, R.drawable.ic_nsfw_on_24dp) { allowNsfw(true) }
            },
            entry(R.string.settings, R.drawable.ic_settings_24dp) { start(SettingsActivity::class.java) }
        )
    }

    private fun list(communities: List<SubscribedSubredditData>, hidingKey: String) =
        if (drawerSettings.getBoolean(hidingKey, false)) emptyList()
        else NameSettings.read(settings, accountName, NamePlace.LIST).list(communities).map { (name, community) ->
            // The drawer stays open, for someone who goes from one community to the next.
            DrawerEntry(name, 0, community.iconUrl) {
                activity.startActivity(ViewSubredditDetailActivity.intent(activity, community.qualified_name))
            }
        }

    private fun start(screen: Class<*>) = activity.startActivity(Intent(activity, screen))

    private fun useDarkTheme(isDark: Boolean) {
        settings.edit().putString(SharedPreferencesUtils.THEME_KEY, if (isDark) "1" else "0").apply()
        theme.setThemeType(when {
            !isDark -> CustomThemeWrapper.LIGHT
            settings.getBoolean(SharedPreferencesUtils.AMOLED_DARK_KEY, false) -> CustomThemeWrapper.AMOLED
            else -> CustomThemeWrapper.DARK
        })
        AppCompatDelegate.setDefaultNightMode(if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO)
    }

    private fun allowNsfw(isAllowed: Boolean) {
        nsfwSettings.edit().putBoolean(accountName.orEmpty() + SharedPreferencesUtils.NSFW_BASE, isAllowed).apply()
        EventBus.getDefault().post(ChangeNSFWEvent(isAllowed))
        update()
    }

    /** The current account, and the way to the others. */
    private inner class Header : RecyclerView.Adapter<DrawerHolder<ItemDrawerHeaderBinding>>() {
        override fun getItemCount() = 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            DrawerHolder(ItemDrawerHeaderBinding.inflate(activity.layoutInflater, parent, false).apply {
                activity.typeface?.let {
                    nameTextView.typeface = it
                    fullNameTextView.typeface = it
                }
                root.setBackgroundColor(theme.colorPrimary)
                nameTextView.setTextColor(theme.toolbarPrimaryTextAndIconColor)
                fullNameTextView.setTextColor(theme.toolbarSecondaryTextColor)
                arrowImageView.imageTintList = ColorStateList.valueOf(theme.toolbarPrimaryTextAndIconColor)
                root.setOnClickListener { toggle() }
            })

        private fun toggle() {
            val isLocked = !isChoosingAccount && DeviceLock.isSet(activity) && securitySettings.getBoolean(
                SharedPreferencesUtils.REQUIRE_AUTHENTICATION_TO_GO_TO_ACCOUNT_SECTION_IN_NAVIGATION_DRAWER, false)
            if (isLocked) {
                DeviceLock.ask(activity, R.string.unlock_account_section, { chooseAccount(true) }, null)
            } else {
                chooseAccount(!isChoosingAccount)
            }
        }

        override fun onBindViewHolder(holder: DrawerHolder<ItemDrawerHeaderBinding>, position: Int) = holder.views.run {
            avatarImageView.updateLayoutParams<ConstraintLayout.LayoutParams> {
                horizontalBias = if (drawerSettings.getBoolean(SharedPreferencesUtils.SHOW_AVATAR_ON_THE_RIGHT, false)) 1f else 0f
            }
            if (accountName == null) {
                nameTextView.setText(R.string.anonymous_account)
                fullNameTextView.setText(R.string.press_here_to_login)
            } else {
                nameTextView.text = account?.display_name?.ifEmpty { null } ?: LemmyUtils.splitFullName(accountName)[0]
                fullNameTextView.text = accountName
            }
            Utils.showIcon(avatarImageView, account?.profileImageUrl)
            Glide.with(bannerImageView).load(account?.bannerImageUrl?.ifEmpty { null }).into(bannerImageView)
            arrowImageView.setImageResource(
                if (isChoosingAccount) R.drawable.ic_baseline_arrow_drop_up_24dp else R.drawable.ic_baseline_arrow_drop_down_24dp)
        }
    }

    /** Below the status bar, the colour of the header stays when it has scrolled away, so nothing runs under the clock. */
    private inner class StatusBarCover : RecyclerView.ItemDecoration() {
        var height = 0
        private val paint = Paint().apply { color = theme.colorPrimary }

        override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            val top = maxOf(0, parent.findViewHolderForAdapterPosition(0)?.itemView?.bottom ?: 0)
            if (top < height) {
                canvas.drawRect(0f, top.toFloat(), parent.width.toFloat(), height.toFloat(), paint)
            }
        }
    }

    private companion object {
        val PAGES = listOf(FeedAction.PROFILE, FeedAction.SUBSCRIPTIONS, FeedAction.INBOX, FeedAction.GROUPS,
            FeedAction.SAVED, FeedAction.UPVOTED, FeedAction.DOWNVOTED, FeedAction.HIDDEN)
        val PAGES_WITHOUT_ACCOUNT = listOf(FeedAction.SUBSCRIPTIONS, FeedAction.GROUPS, FeedAction.HIDDEN)
    }
}
