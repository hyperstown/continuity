package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.view.children
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.tabs.TabLayout
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.CommentActions
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.comment.row.CommentRows
import eu.toldi.infinityforlemmy.comment.row.DiscussionAdapter
import eu.toldi.infinityforlemmy.customtheme.CustomTheme
import eu.toldi.infinityforlemmy.customtheme.PreviewedTheme
import eu.toldi.infinityforlemmy.customtheme.ThemeSamples
import eu.toldi.infinityforlemmy.databinding.ActivityThemePreviewBinding
import eu.toldi.infinityforlemmy.databinding.ItemThemeSampleBinding
import eu.toldi.infinityforlemmy.inbox.ConversationAdapter
import eu.toldi.infinityforlemmy.inbox.PrivateMessage
import eu.toldi.infinityforlemmy.media.MediaLookup
import eu.toldi.infinityforlemmy.navigation.FeedAction
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.PostActions
import eu.toldi.infinityforlemmy.post.PostSettings
import eu.toldi.infinityforlemmy.post.row.PostRow
import eu.toldi.infinityforlemmy.post.row.PostRows
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import eu.toldi.infinityforlemmy.videoautoplay.ExoCreator
import javax.inject.Inject
import javax.inject.Named

/** What the app looks like in a theme. */
class ThemePreviewActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject @field:Named("nsfw_and_spoiler") lateinit var nsfwSettings: SharedPreferences
    @Inject @field:Named("post_history") lateinit var history: SharedPreferences
    @Inject lateinit var exoCreator: ExoCreator
    @Inject lateinit var videos: MediaLookup

    private lateinit var binding: ActivityThemePreviewBinding
    @Suppress("DEPRECATION")
    private val shown by lazy { intent.getSerializableExtra(THEME) as CustomTheme }
    private val theme by lazy { PreviewedTheme(shown) }
    private val account by lazy { currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null) }

    companion object {
        private const val THEME = "theme"
        private const val PAGE_STATE = "page"

        fun intent(context: Context, theme: CustomTheme): Intent = Intent(context, ThemePreviewActivity::class.java).putExtra(THEME, theme)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityThemePreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, false)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.subtitle = shown.name
        applyCustomTheme()
        showPages(savedInstanceState?.getInt(PAGE_STATE) ?: 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE_STATE, binding.tabs.selectedTabPosition)
    }

    private fun showPages(first: Int) {
        val samples = ThemeSamples(account ?: "you@lemmy.example", getString(R.string.post_title_preview),
            getString(R.string.post_content_preview), getString(R.string.comment_preview))
        val pages = listOf(createPosts(samples), createComments(samples), createMessages(samples))
        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                binding.page.adapter = pages[tab.position]
                applyTabColors()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}

            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        listOf(R.string.posts, R.string.comments, R.string.messages).forEachIndexed { position, title ->
            val tab = binding.tabs.newTab()
            Utils.setTitleWithCustomFontToTab(typeface, tab, getString(title))
            binding.tabs.addTab(tab, position == first)
        }
        binding.page.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(list: RecyclerView, dx: Int, dy: Int) = applyTabColors()
        })
    }

    private fun createPosts(samples: ThemeSamples): RecyclerView.Adapter<*> {
        val postSettings = PostSettings.forViewer(this, account, settings, nsfwSettings, history, currentAccount)
            .copy(linkLayout = -1, columns = 1, hideText = false, hideType = false, hideRatio = false, autoplay = false)
        val layouts = listOf(SharedPreferencesUtils.POST_LAYOUT_CARD, SharedPreferencesUtils.POST_LAYOUT_CARD_3)
        return ConcatAdapter(listOf(Header()) + layouts.map { layout ->
            Posts(PostRows(this, Glide.with(this), PostActions(this) { binding.root }, exoCreator, videos, PostRows.Place.COMMUNITY,
                false, postSettings.copy(layout = layout), Nobody), samples.posts)
        })
    }

    private fun createComments(samples: ThemeSamples): RecyclerView.Adapter<*> {
        // These have the most colours.
        val commentSettings = CommentSettings.read(this, settings, currentAccount)
            .copy(buttonsHidden = false, foldCompletely = true, oneLine = false, dividers = true, gaps = false, fewerButtonsFrom = Int.MAX_VALUE)
        val rows = CommentRows(this, Glide.with(this), CommentActions(this), CommentRows.Place.DISCUSSION, commentSettings, mutableSetOf(), Nobody)
        return DiscussionAdapter(rows, Nobody).apply { submitList(samples.comments) }
    }

    private fun createMessages(samples: ThemeSamples): RecyclerView.Adapter<*> {
        val commentSettings = CommentSettings.read(this, settings, currentAccount)
        return ConversationAdapter(this, Glide.with(this), commentSettings, samples.account, Nobody).apply { submitList(samples.messages) }
    }

    /** On a community's screen, the tabs change their colours once the header above them is out of sight. */
    private fun applyTabColors() {
        val isAtTop = !binding.page.canScrollVertically(-1)
        val text = if (isAtTop) theme.tabLayoutWithExpandedCollapsingToolbarTextColor else theme.tabLayoutWithCollapsedCollapsingToolbarTextColor
        binding.tabs.setTabTextColors(text, text)
        binding.tabs.setSelectedTabIndicatorColor(
            if (isAtTop) theme.tabLayoutWithExpandedCollapsingToolbarTabIndicator else theme.tabLayoutWithCollapsedCollapsingToolbarTabIndicator)
        binding.tabs.setBackgroundColor(
            if (isAtTop) theme.tabLayoutWithExpandedCollapsingToolbarTabBackground else theme.tabLayoutWithCollapsedCollapsingToolbarTabBackground)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper() = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        applyFABTheme(binding.button, settings.getBoolean(SharedPreferencesUtils.USE_CIRCULAR_FAB, false))
        binding.bar.root.backgroundTint = ColorStateList.valueOf(theme.bottomAppBarBackgroundColor)
        val icons = binding.bar.linearLayoutBottomAppBar.children.filterIsInstance<ImageView>().toList()
        icons.zip(listOf(FeedAction.HOME, FeedAction.SUBSCRIPTIONS, FeedAction.INBOX, FeedAction.PROFILE)).forEach { (icon, action) ->
            icon.setImageResource(action.icon)
            icon.setColorFilter(theme.bottomAppBarIconColor)
        }
    }

    /** What a community's screen has above the posts. */
    private inner class Header : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = 1

        override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder {
            val views = ItemThemeSampleBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            views.root.setBackgroundColor(theme.tabLayoutWithExpandedCollapsingToolbarTabBackground)
            views.primary.setTextColor(theme.primaryTextColor)
            views.secondary.setTextColor(theme.secondaryTextColor)
            views.subscribe.chipBackgroundColor = ColorStateList.valueOf(theme.unsubscribed)
            views.unsubscribe.chipBackgroundColor = ColorStateList.valueOf(theme.subscribed)
            listOf(views.subscribe, views.unsubscribe).forEach { it.setTextColor(theme.chipTextColor) }
            applyButtonTheme(views.button)
            typeface?.let { Utils.setFontToAllTextViews(views.root, it) }
            return object : RecyclerView.ViewHolder(views.root) {}
        }

        override fun onBindViewHolder(row: RecyclerView.ViewHolder, position: Int) {}
    }

    private class Posts(private val rows: PostRows, private val posts: List<Post>) : RecyclerView.Adapter<PostRow>() {
        override fun getItemCount() = posts.size

        override fun getItemViewType(position: Int) = rows.getType(posts[position])

        override fun onCreateViewHolder(parent: ViewGroup, type: Int) = rows.create(parent, type)

        override fun onBindViewHolder(row: PostRow, position: Int) = row.bind(posts[position])
    }

    /** Nobody can tap the samples, see [eu.toldi.infinityforlemmy.customviews.InertRecyclerView]. */
    private object Nobody : PostRows.Listener, CommentRows.Listener, DiscussionAdapter.Listener, ConversationAdapter.Listener {
        override fun openPost(post: Post) {}

        override fun openComments(post: Post) {}

        override fun openMenu(post: Post) {}

        override fun showOnly(type: Int) {}

        override fun showOnlyNsfw() {}

        override fun open(comment: Comment) {}

        override fun openMenu(comment: Comment) {}

        override fun toggle(comment: Comment) {}

        override fun open(line: DiscussionLine) {}

        override fun showAll() {}

        override fun loadOlder() {}

        override fun openMenu(message: PrivateMessage) {}
    }
}
