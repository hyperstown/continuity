package eu.toldi.infinityforlemmy.fragments

import android.app.Dialog
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.SortType
import eu.toldi.infinityforlemmy.SortTypeSelectionCallback
import eu.toldi.infinityforlemmy.activities.FilteredPostsActivity
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.bottomsheetfragments.CommentMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.PostMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.SortTypeBottomSheetFragment
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.CommentActions
import eu.toldi.infinityforlemmy.comment.CommentSettings
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.comment.row.CommentRow
import eu.toldi.infinityforlemmy.comment.row.CommentRows
import eu.toldi.infinityforlemmy.comment.row.DiscussionAdapter
import eu.toldi.infinityforlemmy.customviews.SwipeAction
import eu.toldi.infinityforlemmy.customviews.SwipeActions
import eu.toldi.infinityforlemmy.databinding.FragmentPostPageBinding
import eu.toldi.infinityforlemmy.events.BlockChangedEvent
import eu.toldi.infinityforlemmy.events.ChangeNetworkStatusEvent
import eu.toldi.infinityforlemmy.filter.PostFilter
import eu.toldi.infinityforlemmy.media.MediaLookup
import eu.toldi.infinityforlemmy.media.VideoPlayers
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.PostActions
import eu.toldi.infinityforlemmy.post.PostFeed
import eu.toldi.infinityforlemmy.post.PostPageModel
import eu.toldi.infinityforlemmy.post.PostSettings
import eu.toldi.infinityforlemmy.post.row.Autoplay
import eu.toldi.infinityforlemmy.post.row.OriginalPostAdapter
import eu.toldi.infinityforlemmy.post.row.PostRows
import eu.toldi.infinityforlemmy.post.row.PostScreenAdapter
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe

/** A post with its comments, below each other or side by side. */
class PostPageFragment : Fragment(), SortTypeSelectionCallback, PostMenuBottomSheetFragment.Host, CommentMenuBottomSheetFragment.Host {

    companion object {
        /** @param arguments the extras of [ViewPostDetailActivity] */
        @JvmStatic
        fun newInstance(arguments: Bundle) = PostPageFragment().apply { this.arguments = arguments }

        @JvmStatic
        fun newInstance(post: Post) = newInstance(Bundle().apply { putParcelable(ViewPostDetailActivity.EXTRA_POST_DATA, post) })
    }

    @Inject
    @field:Named("default")
    lateinit var settings: SharedPreferences

    @Inject
    @field:Named("post_details")
    lateinit var screenSettings: SharedPreferences

    @Inject
    @field:Named("nsfw_and_spoiler")
    lateinit var nsfwSettings: SharedPreferences

    @Inject
    @field:Named("post_history")
    lateinit var history: SharedPreferences

    @Inject
    @field:Named("current_account")
    lateinit var currentAccount: SharedPreferences

    @Inject
    lateinit var players: VideoPlayers

    @Inject
    lateinit var videos: MediaLookup

    override lateinit var postActions: PostActions
        private set
    override lateinit var commentActions: CommentActions
        private set
    override val discussion get() = model

    private lateinit var screen: ViewPostDetailActivity
    private lateinit var model: PostPageModel
    private lateinit var views: FragmentPostPageBinding
    /** The list with the comments, and with the post above them unless they are side by side. */
    private lateinit var list: RecyclerView
    private lateinit var layout: LinearLayoutManager
    private var isSideBySide = false
    private lateinit var swipeActions: SwipeActions
    private lateinit var autoplay: Autoplay

    /** What the lists show. Null until the post is there. */
    private var content: Content? = null
    private var menu: Menu? = null
    private var warning: Dialog? = null
    private var isGoingToThread = false

    private inner class Content(post: Post) {
        val posts = PostRows(screen, Glide.with(this@PostPageFragment), postActions, autoplay, videos, PostRows.Place.SCREEN, true,
            readPostSettings(), PostListener())
        val comments = CommentRows(screen, Glide.with(this@PostPageFragment), commentActions, CommentRows.Place.DISCUSSION,
            readCommentSettings(), model.switched, CommentListener())
        val post = PostScreenAdapter(posts, post)
        val original = OriginalPostAdapter(PostRows(screen, Glide.with(this@PostPageFragment), postActions, null, videos, PostRows.Place.FEED, false,
            readOriginalSettings(), OriginalListener()))
        val discussion = DiscussionAdapter(comments, NoticeListener())
        /** How many rows are above the comments in their list. */
        val rowsBefore get() = if (isSideBySide) 0 else post.itemCount + original.itemCount
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        screen = requireActivity() as ViewPostDetailActivity
        (screen.application as Infinity).appComponent.inject(this)
        model = PostPageModel.of(this)
        postActions = PostActions(screen) { view }
        commentActions = CommentActions(screen)
        content = null
        isGoingToThread = false
        setHasOptionsMenu(true)

        views = FragmentPostPageBinding.inflate(inflater, container, false)
        isSideBySide = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            screenSettings.getBoolean(SharedPreferencesUtils.SEPARATE_POST_AND_COMMENTS_IN_LANDSCAPE_MODE, true)
        } else {
            resources.getBoolean(R.bool.isTablet)
                    && screenSettings.getBoolean(SharedPreferencesUtils.SEPARATE_POST_AND_COMMENTS_IN_PORTRAIT_MODE, false)
        }
        views.commentList.isVisible = isSideBySide
        list = if (isSideBySide) views.commentList else views.postList
        layout = list.layoutManager as LinearLayoutManager
        list.addOnScrollListener(ButtonListener())
        applyTheme()
        keepClearOfSystemBars()

        views.refresh.setOnRefreshListener(model::refresh)
        views.failure.setOnClickListener { model.refresh() }
        autoplay = Autoplay(views.postList, viewLifecycleOwner, players)
        swipeActions = SwipeActions(list, settings, screen.customThemeWrapper, false, object : SwipeActions.Target {
            override fun canSwipe(holder: RecyclerView.ViewHolder) = holder is CommentRow

            override fun run(holder: RecyclerView.ViewHolder, action: SwipeAction) = (holder as CommentRow).runSwipeAction(action)
        })
        EventBus.getDefault().register(this)
        return views.root
    }

    private fun applyTheme() {
        val theme = screen.customThemeWrapper
        views.refresh.setProgressBackgroundColorSchemeColor(theme.circularProgressBarBackground)
        views.refresh.setColorSchemeColors(theme.colorAccent)
        views.failureText.setTextColor(theme.secondaryTextColor)
        screen.typeface?.let(views.failureText::setTypeface)
    }

    private fun keepClearOfSystemBars() {
        if (!screen.isImmersiveInterfaceRespectForcedEdgeToEdge) {
            return
        }
        // Below the last row, the layout leaves room for the button.
        val room = list.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(views.root) { _, insets ->
            val bottom = room + Utils.getInsets(insets, false, screen.isForcedImmersiveInterface).bottom
            views.postList.updatePadding(bottom = bottom)
            views.commentList.updatePadding(bottom = bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        model.post.observe(viewLifecycleOwner) { it?.let(::showPost) }
        model.original.observe(viewLifecycleOwner) { content?.original?.post = it }
        model.lines.observe(viewLifecycleOwner) { showLines() }
        model.postFailure.observe(viewLifecycleOwner, ::showFailure)
        model.isRefreshing.observe(viewLifecycleOwner) { views.refresh.isRefreshing = it }
        model.refreshFailure.observe(viewLifecycleOwner) { it?.let(::reportFailure) }
        model.sort.observe(viewLifecycleOwner) { screen.displaySortType() }
    }

    override fun onStart() {
        super.onStart()
        updateSettings()
    }

    override fun onResume() {
        super.onResume()
        content?.posts?.onResume()
        model.recordVisit(postActions)
    }

    override fun onDestroyView() {
        model.place = getPlace()
        EventBus.getDefault().unregister(this)
        warning?.dismiss()
        warning = null
        super.onDestroyView()
    }

    // What the lists show

    private fun showPost(post: Post) {
        if (post.isNSFW && !postActions.isOwn(post) && !SharedPreferencesUtils.isNsfwAllowed(settings, nsfwSettings, getAccount())) {
            warn()
            return
        }
        val content = content
        if (content != null) {
            content.post.showChange()
        } else {
            showContent(post)
            if (isResumed) {
                model.recordVisit(postActions)
            }
        }
        updateMenu()
        screen.displaySortType()
    }

    /**
     * With sensitive content turned off, an NSFW post that was opened directly, from a link or a notification, shows a
     * warning instead, and leaving is the only choice. Its own author knows what is in it.
     */
    private fun warn() {
        if (warning == null) {
            warning = MaterialAlertDialogBuilder(screen, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.warning)
                .setMessage(R.string.this_post_contains_sensitive_content)
                .setPositiveButton(R.string.leave) { _, _ -> screen.finish() }
                .setCancelable(false)
                .show()
        }
    }

    private fun showContent(post: Post) {
        val content = Content(post)
        this.content = content
        content.original.post = model.original.value
        if (isSideBySide) {
            views.postList.adapter = ConcatAdapter(content.post, content.original)
            views.commentList.adapter = content.discussion
        } else {
            views.postList.adapter = ConcatAdapter(content.post, content.original, content.discussion)
        }
        showLines()
    }

    private fun showLines() {
        val lines = model.lines.value ?: return
        content?.discussion?.submitList(lines, ::goOn)
    }

    private fun readPostSettings(): PostSettings {
        val read = PostSettings.forScreen(screen, getAccount(), settings, screenSettings, nsfwSettings, history, currentAccount)
        // Next to its comments, the post is always on the screen, so a video would never stop.
        return if (isSideBySide) read.withoutAutoplay() else read
    }

    /** A row as small as possible: most of what is in there is also in the post. */
    private fun readOriginalSettings() = PostSettings.forViewer(screen, getAccount(), settings, nsfwSettings, history, currentAccount)
        .copy(layout = SharedPreferencesUtils.POST_LAYOUT_COMPACT, linkLayout = -1, columns = 1, compactButtonsHidden = false)

    private fun readCommentSettings() = CommentSettings.read(screen, settings, currentAccount)

    private fun getAccount() = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)

    /** Takes over what the user has changed in the settings. */
    private fun updateSettings() {
        swipeActions.applySettings(true)
        val content = content ?: return
        if (readPostSettings() != content.posts.settings || readCommentSettings() != content.comments.settings) {
            val lists = listOf(views.postList, views.commentList)
            val positions = lists.map { it.layoutManager!!.onSaveInstanceState() }
            showContent(model.post.value!!)
            lists.zip(positions) { list, position -> list.layoutManager!!.onRestoreInstanceState(position) }
        }
    }

    private fun showFailure(failure: LoadFailure?) {
        views.failure.isVisible = failure != null
        views.failureText.text = failure?.let { getString(R.string.load_post_error) + "\n" + it.describe(screen) }
    }

    private fun reportFailure(failure: LoadFailure) {
        model.refreshFailure.value = null
        Snackbar.make(views.root, getString(R.string.refresh_post_failed) + "\n" + failure.describe(screen), Snackbar.LENGTH_LONG)
            .setAction(R.string.retry) { model.refresh() }
            .show()
    }

    // Finding the way

    /** Goes where the user was before, or to the comment that they want to see, as soon as the list has it. */
    private fun goOn() {
        val discussion = content?.discussion ?: return
        model.place?.let {
            model.place = null
            // The lists find their places by themselves, unless the comments were in the other one.
            if (it.isSideBySide != isSideBySide) {
                goTo(discussion.find(it.comment), it.offset)
            }
        }

        val target = model.target ?: return
        val position = discussion.find(target)
        if (position != RecyclerView.NO_POSITION) {
            model.target = null
            val row = list.children.firstOrNull {
                val holder = list.getChildViewHolder(it)
                holder.bindingAdapter === discussion && holder.bindingAdapterPosition == position
            }
            val visible = Rect()
            val height = if (list.getLocalVisibleRect(visible)) visible.height() else resources.displayMetrics.heightPixels
            // Nothing moves if the user can see it.
            val isInSight = when {
                row == null || row.top < 0 -> false
                // The search covers a part of the lower half.
                target == model.found -> row.top < height / 2
                else -> row.top < height * 3 / 4 || row.bottom <= height
            }
            if (!isInSight) {
                // Above it there is room for what it answers.
                goTo(position, height / 3)
            }
        } else if (DiscussionLine.Wait !in discussion.currentList) {
            model.target = null
        }
    }

    /** @param position of a comment, without the rows before them */
    private fun goTo(position: Int, offset: Int) {
        if (position != RecyclerView.NO_POSITION) {
            layout.scrollToPositionWithOffset(content!!.rowsBefore + position, offset)
        }
    }

    /** The first comment on the screen, or null if the user has not scrolled to the comments yet. */
    private fun getPlace(): PostPageModel.Place? {
        val content = content ?: return null
        val first = layout.findFirstVisibleItemPosition() - content.rowsBefore
        if (first < 0 || first == 0 && (layout.findViewByPosition(content.rowsBefore)?.top ?: 0) >= 0) {
            return null
        }
        for (position in first..layout.findLastVisibleItemPosition() - content.rowsBefore) {
            val line = content.discussion.currentList.getOrNull(position)
            if (line is DiscussionLine.Shown) {
                return PostPageModel.Place(isSideBySide, line.comment.id, layout.findViewByPosition(content.rowsBefore + position)?.top ?: 0)
            }
        }
        return null
    }

    fun goToTop() {
        for (list in listOf(views.postList, views.commentList)) {
            (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(0, 0)
        }
    }

    /** Goes to the next comment on the post itself, or to the one before. */
    fun goToNextThread(isForward: Boolean) {
        val content = content ?: return
        val first = layout.findFirstVisibleItemPosition()
        if (first == RecyclerView.NO_POSITION) {
            return
        }
        // If the first one is cut off, the way back leads to its start.
        val isCutOff = (layout.findViewByPosition(first)?.top ?: 0) < 0
        val position = content.discussion.findThread(first - content.rowsBefore + if (!isForward && isCutOff) 1 else 0, isForward)
        if (position != RecyclerView.NO_POSITION) {
            isGoingToThread = true
            layout.startSmoothScroll(object : LinearSmoothScroller(screen) {
                override fun getVerticalSnapPreference() = SNAP_TO_START
            }.apply { targetPosition = content.rowsBefore + position })
        }
    }

    /** Shows the button that leads to the next thread when it is of use. */
    private inner class ButtonListener : RecyclerView.OnScrollListener() {
        private val isLocked = settings.getBoolean(SharedPreferencesUtils.LOCK_JUMP_TO_NEXT_TOP_LEVEL_COMMENT_BUTTON, false)
        private val isShownOnTheWayDown = settings.getBoolean(SharedPreferencesUtils.SWIPE_UP_TO_HIDE_JUMP_TO_NEXT_TOP_LEVEL_COMMENT_BUTTON, false)

        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            if (isGoingToThread || isLocked) {
                return
            }
            if (recyclerView.canScrollVertically(1) && isShownOnTheWayDown == dy > 0) screen.showFab() else screen.hideFab()
        }

        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
            if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                isGoingToThread = false
            }
        }
    }

    /** Goes to the next comment with these words, or to the one before. */
    fun search(words: String, isForward: Boolean) {
        if (!model.search(words, isForward)) {
            Toast.makeText(screen, R.string.no_comments, Toast.LENGTH_SHORT).show()
        }
    }

    fun endSearch() = model.endSearch()

    // The menu

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.view_post_detail_fragment, menu)
        screen.applyMenuItemTheme(menu)
        this.menu = menu
        updateMenu()
    }

    private fun updateMenu() {
        val menu = menu ?: return
        val post = model.post.value ?: return
        menu.findItem(R.id.action_view_media_alt_text).isVisible = !post.altText.isNullOrEmpty()
        menu.findItem(R.id.action_comment_view_post_detail_fragment).isVisible = true
        menu.findItem(R.id.action_sort_view_post_detail_fragment).isVisible = true
        menu.findItem(R.id.action_more_view_post_detail_fragment).isVisible = true
        val save = menu.findItem(R.id.action_save_view_post_detail_fragment)
        save.isVisible = postActions.isSignedIn
        save.icon = AppCompatResources.getDrawable(screen,
            if (post.isSaved) R.drawable.ic_bookmark_toolbar_24dp else R.drawable.ic_bookmark_border_toolbar_24dp)?.mutate()?.apply {
            setTint(screen.customThemeWrapper.toolbarPrimaryTextAndIconColor)
        }
        Utils.setTitleWithCustomFontToMenuItem(screen.typeface, save,
            getString(if (post.isSaved) R.string.action_unsave_post else R.string.action_save_post))
    }

    @Deprecated("Android offers another way")
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val post = model.post.value
        when (item.itemId) {
            R.id.action_search_view_post_detail_fragment -> screen.toggleSearchPanel()
            R.id.action_refresh_view_post_detail_fragment -> model.refresh()
            R.id.action_comment_view_post_detail_fragment -> writeComment()
            R.id.action_save_view_post_detail_fragment -> post?.let { postActions.setSaved(it, !it.isSaved) }
            R.id.action_sort_view_post_detail_fragment ->
                model.sort.value?.let { SortTypeBottomSheetFragment.show(this, SortTypeBottomSheetFragment.Choice.COMMENTS, it) }
            R.id.action_view_media_alt_text -> MaterialAlertDialogBuilder(screen, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.view_media_alt_text)
                .setMessage(post?.altText)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            R.id.action_more_view_post_detail_fragment -> post?.let { PostMenuBottomSheetFragment.show(this, it) }
            else -> return false
        }
        return true
    }

    /** How the comments are sorted, or null until that is known. */
    fun getSortType(): SortType.Type? = if (view == null) null else model.sort.value

    /** Null until the post is there. */
    fun getCommentCount(): Int? = if (view == null) null else model.post.value?.nComments

    override fun sortTypeSelected(sortType: SortType) = model.sortBy(sortType.type)

    private fun writeComment() {
        model.post.value?.let(postActions::comment)
    }

    // Taps

    private inner class PostListener : PostRows.Listener {
        // It is open already.
        override fun openPost(post: Post) = Unit

        override fun openComments(post: Post) = writeComment()

        override fun openMenu(post: Post) = PostMenuBottomSheetFragment.show(this@PostPageFragment, post)

        override fun showOnly(type: Int) = openCommunity(PostFilter().apply { allowOnlyType(type) })

        override fun showOnlyNsfw() = openCommunity(PostFilter().apply { onlyNsfw = true })

        private fun openCommunity(filter: PostFilter) {
            val community = model.post.value!!.subredditNamePrefixed
            startActivity(FilteredPostsActivity.intent(screen, PostFeed.community(community), filter))
        }
    }

    private inner class OriginalListener : PostRows.Listener {
        override fun openPost(post: Post) = startActivity(ViewPostDetailActivity.intent(screen, post))

        override fun openComments(post: Post) = openPost(post)

        override fun openMenu(post: Post) = PostMenuBottomSheetFragment.show(this@PostPageFragment, post)

        // Its labels do not lead anywhere.
        override fun showOnly(type: Int) = Unit

        override fun showOnlyNsfw() = Unit
    }

    private inner class CommentListener : CommentRows.Listener {
        // It is open already.
        override fun open(comment: Comment) = Unit

        override fun openMenu(comment: Comment) = CommentMenuBottomSheetFragment.show(this@PostPageFragment, comment)

        override fun toggle(comment: Comment) = model.toggle(comment.id, content!!.comments.settings.foldCompletely)

        override fun foldThread(comment: Comment) = model.foldThread(comment.id)
    }

    private inner class NoticeListener : DiscussionAdapter.Listener {
        override fun open(line: DiscussionLine) = when (line) {
            is DiscussionLine.Continuation -> startActivity(ViewPostDetailActivity.intent(screen, line.parent))
            is DiscussionLine.None -> if (!line.isThread) writeComment() else Unit
            else -> model.load(line)
        }

        override fun showAll() = model.showAll()
    }

    override fun findComment(id: Int) = model.find(id)

    // What happens on other screens

    @Subscribe
    fun onNetworkChanged(event: ChangeNetworkStatusEvent) = updateSettings()

    @Subscribe
    fun onBlockChanged(event: BlockChangedEvent) {
        // Another screen on top of this one can also have blocked somebody.
        if (event.isBlocked && isResumed && model.post.value?.let(event.block::covers) == true) {
            screen.finish()
        }
    }
}
