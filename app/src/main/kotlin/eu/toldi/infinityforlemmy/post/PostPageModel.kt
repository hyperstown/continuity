package eu.toldi.infinityforlemmy.post

import android.app.Application
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.fragment.app.Fragment
import androidx.lifecycle.AbstractSavedStateViewModelFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.SortType.Type
import eu.toldi.infinityforlemmy.activities.ViewPostDetailActivity
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.blocks.Block
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.CommentTree
import eu.toldi.infinityforlemmy.comment.DiscussionLine
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Loading
import eu.toldi.infinityforlemmy.comment.DiscussionLine.Mark
import eu.toldi.infinityforlemmy.comment.PostVisits
import eu.toldi.infinityforlemmy.events.BlockChangedEvent
import eu.toldi.infinityforlemmy.events.CommentChangedEvent
import eu.toldi.infinityforlemmy.events.CommentSentEvent
import eu.toldi.infinityforlemmy.events.FiltersChangedEvent
import eu.toldi.infinityforlemmy.events.PostChangedEvent
import eu.toldi.infinityforlemmy.filter.CommentFilter
import eu.toldi.infinityforlemmy.filter.FilterPlace
import eu.toldi.infinityforlemmy.filter.PostFilter
import eu.toldi.infinityforlemmy.inbox.InboxKind
import eu.toldi.infinityforlemmy.inbox.ReadMarker
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.json.JSONObject
import retrofit2.Call

/**
 * A post and its comments: loads them, and keeps them and what the user has done with them while the screen turns.
 *
 * @param state outlives the app when Android ends it in the background
 * @param arguments the extras of [ViewPostDetailActivity]
 */
class PostPageModel(application: Application, private val state: SavedStateHandle, private val arguments: Bundle) :
    AndroidViewModel(application) {

    companion object {
        /** How many comments come at once when their replies are left out. More than that, Lemmy does not send. */
        private const val PAGE = 50
        /** So many of the comments that the opened one answers are there from the start. */
        private const val PARENTS = 2
        private const val MORE_PARENTS = 5

        private const val THREAD = "thread"
        private const val LAST_VISIT = "last_visit"
        private const val NOTICE = "notice"

        /** The model of a page whose arguments are the extras of [ViewPostDetailActivity]. */
        fun of(page: Fragment): PostPageModel {
            val application = page.requireActivity().application
            val arguments = page.requireArguments()
            // The post itself can be large, so it is not saved a second time.
            return ViewModelProvider(page, object : AbstractSavedStateViewModelFactory(page, null) {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(key: String, type: Class<T>, handle: SavedStateHandle) =
                    PostPageModel(application, handle, arguments) as T
            })[PostPageModel::class.java]
        }
    }

    @Inject
    @field:Named("no_oauth")
    lateinit var retrofit: RetrofitHolder

    @Inject
    @field:Named("default")
    lateinit var settings: SharedPreferences

    @Inject
    @field:Named("sort_type")
    lateinit var sorts: SharedPreferences

    @Inject
    @field:Named("post_details")
    lateinit var screenSettings: SharedPreferences

    @Inject
    @field:Named("nsfw_and_spoiler")
    lateinit var nsfwSettings: SharedPreferences

    @Inject
    @field:Named("current_account")
    lateinit var currentAccount: SharedPreferences

    @Inject
    lateinit var database: RedditDataRoomDatabase

    @Inject
    lateinit var enricher: PostEnricher

    @Inject
    lateinit var executor: Executor

    /** Null until it is there. The object stays the same when the post changes. */
    val post: LiveData<Post?> get() = shownPost
    private val shownPost = MutableLiveData<Post?>()

    /** The post that this one was made from, if its text says so and the instance knows it. */
    val original: LiveData<Post?> get() = shownOriginal
    private val shownOriginal = MutableLiveData<Post?>()
    /** What was asked for. */
    private var originalAddress: String? = null

    /** Why there is no post. */
    val postFailure: LiveData<LoadFailure?> get() = shownPostFailure
    private val shownPostFailure = MutableLiveData<LoadFailure?>()

    /** Everything below the post. There is nothing before the post is there. */
    val lines: LiveData<List<DiscussionLine>> get() = shownLines
    private val shownLines = MutableLiveData<List<DiscussionLine>>()

    /** Whether what is there already is being loaded again, or nothing is there yet. */
    val isRefreshing: LiveData<Boolean> get() = shownRefreshing
    private val shownRefreshing = MutableLiveData(false)

    /** Why the post or its comments could not be loaded again. The screen tells the user once, and clears it. */
    val refreshFailure = MutableLiveData<LoadFailure?>()

    /** How the comments are sorted, or null until that is known. */
    val sort: LiveData<Type?> get() = shownSort
    private val shownSort = MutableLiveData<Type?>()

    /** The comment that the user wants to see next. The screen scrolls there once it has it, and clears this. */
    var target: Int? = null

    /** Where the user was in the comments when the screen went away. */
    var place: Place? = null

    /** The ids of the comments whose buttons the user has hidden or brought back. */
    val switched = HashSet<Int>()

    /** @property offset how far the comment was from the top, in pixels */
    class Place(val isSideBySide: Boolean, val comment: Int, val offset: Int)

    /** The full name, or null without an account. */
    private val account: String?
    private val token: String?
    private val api: LemmyAPI
    private val postId: Int
    private val sortsPerCommunity: Boolean

    private val tree: CommentTree
    private var filters: List<CommentFilter>? = null
    /** The people whom the user has blocked since the comments were loaded. */
    private val blocked = HashSet<Int>()
    /** The comment that has the words that the user is looking for. */
    var found: Int? = null
        private set

    private var isLoadingPost = false
    private var isLoadingComments = false
    private var commentsFailure: LoadFailure? = null
    /** Counts how often other comments were asked for, so that late answers can be told apart. */
    private var round = 0
    private var wantedParents = PARENTS
    private var parentsLoading = Loading.NOT_YET
    /** The next page of comments on the post itself that did not come with the first answer, or 0 if there is none. */
    private var restPage = 0
    private var restLoading = Loading.NOT_YET
    /** A comment that the user has just written, for when the whole discussion is there. */
    private var written: Comment? = null
    /** Whether the instance knows by now that the user has seen the comments. */
    private var isVisitCounted = false

    /** The comment that the user came for, or 0 if they see the whole discussion. */
    private var thread: Int
        get() = state[THREAD] ?: arguments.getInt(ViewPostDetailActivity.EXTRA_SINGLE_COMMENT_ID)
        set(value) = state.set(THREAD, value)

    /** Whether the user sees the whole discussion, rather than one thread. */
    val isWhole get() = thread == 0

    /** When the user opened the post before, 0 if they never did, or -1 as long as they have not seen the page. */
    private var lastVisit: Long
        get() = state[LAST_VISIT] ?: -1
        set(value) = state.set(LAST_VISIT, value)

    init {
        (application as Infinity).appComponent.inject(this)
        account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        token = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        api = retrofit.retrofit.create(LemmyAPI::class.java)
        sortsPerCommunity = settings.getBoolean(SharedPreferencesUtils.SAVE_SORT_TYPE, true)
                && settings.getBoolean(SharedPreferencesUtils.COMMUNITY_COMMENT_SORT, false)
        tree = CommentTree(settings.getBoolean(SharedPreferencesUtils.SHOW_TOP_LEVEL_COMMENTS_FIRST, false), ::isAllowed)

        @Suppress("DEPRECATION")
        val opened: Post? = arguments.getParcelable(ViewPostDetailActivity.EXTRA_POST_DATA)
        postId = opened?.id ?: arguments.getInt(ViewPostDetailActivity.EXTRA_POST_ID)
        val wasHere = lastVisit >= 0
        if (!wasHere && thread != 0) {
            target = thread
        }
        EventBus.getDefault().register(this)
        // The list that it is from goes on with its own object.
        opened?.let { takePost(it.copy()) }
        if (opened == null || wasHere) {
            loadPost()
        }
        if (opened != null || !sortsPerCommunity) {
            loadComments()
        }
        markNoticeAsRead()
    }

    override fun onCleared() {
        EventBus.getDefault().unregister(this)
        round++
    }

    // Loading

    /** Loads the post and its comments again. What is there stays until then. */
    fun refresh() {
        shownPostFailure.value = null
        if (!isLoadingPost) {
            loadPost()
        }
        if (post.value != null || !sortsPerCommunity) {
            loadComments()
        }
    }

    private fun loadPost() {
        isLoadingPost = true
        showProgress()
        FetchPost.fetchPost(retrofit.retrofit, postId, token, enricher, object : ApiCall.Listener<Post> {
            override fun onSuccess(result: Post) {
                isLoadingPost = false
                isVisitCounted = true
                val isFirst = post.value == null
                if (isFirst) {
                    takePost(result.copy())
                }
                renew(result)
                if (isFirst) {
                    if (sortsPerCommunity) loadComments() else show()
                }
                showProgress()
            }

            override fun onFailure(failure: LoadFailure) {
                isLoadingPost = false
                (if (post.value == null) shownPostFailure else refreshFailure).value = failure
                showProgress()
            }
        })
    }

    private fun takePost(post: Post) {
        shownPost.value = post
        readFilters(post.subredditNamePrefixed)
        findOriginal(post)
    }

    private fun findOriginal(post: Post) {
        val address = CrosspostText.findOriginal(post.selfText)
        if (address == originalAddress || !screenSettings.getBoolean(SharedPreferencesUtils.SHOW_ORIGINAL_POST, true)) {
            return
        }
        originalAddress = address
        shownOriginal.value = null
        if (address == null) {
            return
        }
        ApiCall.start(api.resolveObject(address, token), { body ->
            ParsePost.parseBasicData(JSONObject(body).getJSONObject("post")).also { enricher.enrich(listOf(it)) }
        }, object : ApiCall.Listener<Post> {
            override fun onSuccess(result: Post) {
                val isShown = !result.isDeleted && !result.isRemoved
                        && (!result.isNSFW || SharedPreferencesUtils.isNsfwAllowed(settings, nsfwSettings, account))
                if (address == originalAddress && result.id != postId && isShown) {
                    shownOriginal.value = result
                }
            }

            // The text still has the link.
            override fun onFailure(failure: LoadFailure) = Unit
        })
    }

    private fun readFilters(community: String) = executor.execute {
        val found = database.filterDao().commentFilters.filter { FilterPlace.isForCommunity(it.places, community) }
        Handler(Looper.getMainLooper()).post {
            filters = found
            tree.filterAgain()
            show()
        }
    }

    /** Takes over what the instance has just sent about the post, on this screen and those behind it. */
    private fun renew(result: Post) {
        // From now on, the instance counts the comments as read. This screen still tells how many were new.
        post.value?.newComments = result.newComments
        result.newComments = 0
        result.isRead = true
        result.isHidden = result.isHidden || result.id.toString() in HidePost.getHiddenIds(settings, account, retrofit.baseURL)
        PostActions.renew(result)
    }

    private fun loadComments() {
        round++
        isLoadingComments = true
        commentsFailure = null
        parentsLoading = Loading.NOT_YET
        val sort = sort.value ?: readSort().also { shownSort.value = it }
        val thread = thread.takeIf { it != 0 }
        show()
        request(getReplies(sort, thread), ::failComments) { answer ->
            val opened = answer.firstOrNull { it.id == thread }
            if (opened == null) {
                showComments(answer, thread)
            } else {
                loadParents(opened, wantedParents) { parents -> showComments(answer, thread, parents) }
            }
        }
    }

    private fun failComments(failure: LoadFailure) {
        isLoadingComments = false
        if (tree.isEmpty) {
            commentsFailure = failure
        } else {
            refreshFailure.value = failure
        }
        show()
    }

    private fun showComments(answer: List<Comment>, thread: Int?, parents: List<Comment> = emptyList()) {
        isLoadingComments = false
        tree.show(answer, thread)
        tree.addSingle(parents)
        // All comments on the post itself come before any replies to them.
        val isCutOff = thread == null && answer.size >= CommentTree.MAX_ANSWER && answer.last().depth == 0
        restPage = if (isCutOff) CommentTree.MAX_ANSWER / PAGE + 1 else 0
        restLoading = Loading.NOT_YET
        written?.let(::showWritten)
        show()
    }

    /** Asks for the tree below a comment and the comment itself, or for all comments on the post. */
    private fun getReplies(sort: Type?, parent: Int?) =
        api.getComments("All", sort?.value, CommentTree.LEVELS, null, null, null, null, postId, parent, null, token)

    /** Sends a request for comments. Its answer does not matter any more once other ones are wanted. */
    private fun request(call: Call<String>, onFailure: (LoadFailure) -> Unit, onSuccess: (List<Comment>) -> Unit) {
        val current = round
        ApiCall.start(call, Comment::readList, object : ApiCall.Listener<List<Comment>> {
            override fun onSuccess(result: List<Comment>) {
                if (round == current) {
                    onSuccess(result)
                }
            }

            override fun onFailure(failure: LoadFailure) {
                if (round == current) {
                    onFailure(failure)
                }
            }
        })
    }

    /** @param onDone gets those of the [count] comments above the given one that could be loaded */
    private fun loadParents(comment: Comment, count: Int, onDone: (List<Comment>) -> Unit) {
        val ids = comment.path.dropLast(1).takeLast(count)
        val parents = ArrayList<Comment>()
        var waiting = ids.size
        if (waiting == 0) {
            onDone(parents)
        }
        val current = round
        for (id in ids) {
            ApiCall.start(api.getComment(id, token), Comment::readAnswer, object : ApiCall.Listener<Comment> {
                override fun onSuccess(result: Comment) {
                    parents += result
                    goOn()
                }

                override fun onFailure(failure: LoadFailure) = goOn()

                private fun goOn() {
                    waiting--
                    if (waiting == 0 && round == current) {
                        onDone(parents)
                    }
                }
            })
        }
    }

    // More comments

    /** Loads what the line stands for. */
    fun load(line: DiscussionLine) {
        when (line) {
            is DiscussionLine.More -> loadReplies(line.parent)
            is DiscussionLine.Thread -> loadMoreParents()
            is DiscussionLine.Rest -> loadRest()
            is DiscussionLine.Failed -> loadComments()
            else -> Unit
        }
    }

    private fun loadReplies(parent: Int) {
        tree.setLoading(parent, Loading.NOW)
        show()
        request(getReplies(sort.value, parent), {
            tree.setLoading(parent, Loading.FAILED)
            show()
        }) { answer ->
            tree.add(answer, parent)
            show()
        }
    }

    /** @param next a comment to go to once it is there */
    private fun loadMoreParents(next: Int? = null) {
        val top = tree.top?.let(tree::get) ?: return
        if (parentsLoading == Loading.NOW) {
            return
        }
        parentsLoading = Loading.NOW
        show()
        loadParents(top, MORE_PARENTS) { parents ->
            parentsLoading = if (parents.isEmpty()) Loading.FAILED else Loading.NOT_YET
            wantedParents += parents.size
            tree.addSingle(parents)
            next?.let { target = it }
            show()
        }
    }

    private fun loadRest() {
        if (restPage == 0 || restLoading == Loading.NOW) {
            return
        }
        restLoading = Loading.NOW
        show()
        request(api.getComments("All", sort.value?.value, null, restPage, PAGE, null, null, postId, null, null, token), {
            restLoading = Loading.FAILED
            show()
        }) { answer ->
            restLoading = Loading.NOT_YET
            restPage = if (answer.size < PAGE) 0 else restPage + 1
            tree.addSingle(answer)
            show()
        }
    }

    /** Leaves the thread for the whole discussion. */
    fun showAll() {
        thread = 0
        startAgain()
    }

    private fun startAgain() {
        tree.show(emptyList(), null)
        restPage = 0
        loadComments()
    }

    // Sorting

    fun sortBy(type: Type) {
        if (settings.getBoolean(SharedPreferencesUtils.SAVE_SORT_TYPE, true)) {
            sorts.edit().putString(getSortKey(), type.name).apply()
        }
        shownSort.value = type
        startAgain()
    }

    private fun readSort(): Type {
        // Like Lemmy itself
        val general = Type.read(sorts.getString(SharedPreferencesUtils.SORT_TYPE_POST_COMMENT, null), Type.HOT)
        return Type.read(sorts.getString(getSortKey(), null), general)
    }

    private fun getSortKey() = SharedPreferencesUtils.SORT_TYPE_POST_COMMENT +
            if (sortsPerCommunity) ":${account ?: "-"}:${post.value?.subredditNamePrefixed}" else ""

    // What to show

    private fun showProgress() {
        shownRefreshing.value = isLoadingPost || isLoadingComments && !tree.isEmpty
    }

    private fun show() {
        showProgress()
        if (post.value == null) {
            return
        }
        val comments = if (filters == null) emptyList() else tree.lines()
        shownLines.value = ArrayList<DiscussionLine>().apply {
            if (thread != 0) {
                add(DiscussionLine.Thread(tree.top?.let(tree::get)?.parentId != null, parentsLoading))
            }
            val failure = commentsFailure
            when {
                comments.isNotEmpty() -> comments.mapTo(this) { if (it is DiscussionLine.Shown) it.copy(mark = getMark(it.comment)) else it }
                isLoadingComments || filters == null -> add(DiscussionLine.Wait)
                failure != null -> add(DiscussionLine.Failed(failure))
                else -> add(DiscussionLine.None(thread != 0))
            }
            if (restPage > 0) {
                add(DiscussionLine.Rest(restLoading))
            }
        }
    }

    private fun getMark(comment: Comment): Mark = when {
        comment.id == found -> Mark.FOUND
        comment.id == thread -> Mark.OPENED
        lastVisit > 0 && comment.published > lastVisit && !comment.isBy(account)
                && settings.getBoolean(SharedPreferencesUtils.HIGHLIGHT_NEW_COMMENTS, true) -> Mark.NEW
        else -> Mark.NONE
    }

    private fun isAllowed(comment: Comment) = comment.isBy(account)
            || comment.author.id !in blocked && filters.orEmpty().all { it.allows(comment) }

    // What the user does

    /** The comment as it is now, or null if it is not there. */
    fun find(id: Int): Comment? = tree[id]

    /**
     * Folds the comment, or unfolds it.
     *
     * @param mayVanish whether the comment itself gets so small that the user could lose sight of it
     */
    fun toggle(id: Int, mayVanish: Boolean) {
        tree.toggle(id)
        if (mayVanish) {
            target = id
        }
        show()
    }

    /** Folds the whole thread that the comment belongs to. */
    fun foldThread(id: Int) {
        target = tree.foldThread(id)
        show()
    }

    /** Goes to the comment that this one answers. */
    fun openParent(comment: Comment) {
        val parent = comment.parentId ?: return
        if (tree[parent] == null) {
            loadMoreParents(parent)
        } else {
            tree.reveal(parent)
            target = parent
            show()
        }
    }

    /** Goes to the next comment with these words, or to the one before. Returns whether there is any. */
    fun search(words: String, isForward: Boolean): Boolean {
        val next = tree.find(words, found, isForward)
        found = next?.id
        next?.let {
            tree.reveal(it.id)
            target = it.id
        }
        show()
        return next != null
    }

    fun endSearch() {
        if (found != null) {
            found = null
            show()
        }
    }

    /**
     * Has to be called whenever the user sees the post. Tells the instance about it, unless that is switched off, and
     * remembers which comments are new. Lists do not have all there is to know about a post, so the rest is loaded then.
     */
    fun recordVisit(actions: PostActions) {
        val post = post.value ?: return
        actions.markAsRead(post)
        if (lastVisit < 0) {
            lastVisit = PostVisits.visit(getApplication(), account,
                currentAccount.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, retrofit.baseURL), postId, System.currentTimeMillis())
            show()
        }
        if (!isVisitCounted) {
            isVisitCounted = true
            // The instance counts the post as read if it knows who asks.
            val isKnown = actions.remembersReadPosts()
            val client = if (isKnown) retrofit.retrofit else retrofit.forAccount(retrofit.baseURL, null)
            FetchPost.fetchPost(client, postId, token.takeIf { isKnown }, enricher, object : ApiCall.Listener<Post> {
                override fun onSuccess(result: Post) {
                    if (isKnown || token == null) {
                        renew(result)
                    } else {
                        // The answer does not know about the user's votes and so on.
                        post.crossposts = result.crossposts
                        shownPost.value = post
                    }
                }

                // What the list had is enough to go on with.
                override fun onFailure(failure: LoadFailure) = Unit
            })
        }
    }

    /** The user came from a notification about a comment. */
    private fun markNoticeAsRead() {
        val id: Int = state[NOTICE] ?: arguments.getInt(ViewPostDetailActivity.EXTRA_NOTICE_ID)
        if (id != 0) {
            state[NOTICE] = 0
            val kind = InboxKind.valueOf(arguments.getString(ViewPostDetailActivity.EXTRA_NOTICE_KIND)!!)
            ReadMarker(getApplication()).mark(kind, id, isRead = true, isQuiet = true)
        }
    }

    // What happens on other screens, or with what the user does here

    @Subscribe
    fun onPostChanged(event: PostChangedEvent) {
        original.value?.takeIf { it.id == event.post.id }?.let {
            it.update(event.post)
            shownOriginal.value = it
        }
        val post = post.value
        if (post == null || post.id != event.post.id) {
            return
        }
        // The screen goes on telling how many were new when it was opened. In a post that never was before, all are.
        val newComments = if (post.newComments == post.nComments) event.post.nComments else post.newComments
        post.update(event.post)
        post.newComments = newComments
        shownPost.value = post
        findOriginal(post)
    }

    @Subscribe
    fun onCommentChanged(event: CommentChangedEvent) {
        if (tree[event.comment.id] != null) {
            tree.update(event.comment)
            show()
        }
    }

    @Subscribe
    fun onCommentSent(event: CommentSentEvent) {
        val comment = event.comment
        val post = post.value
        if (post == null || comment.postId != post.id) {
            return
        }
        if (!event.isCounted) {
            event.isCounted = true
            PostActions.countComment(post)
        }
        if (thread != 0 && comment.path.none { tree[it] != null }) {
            // It is not in this thread.
            written = comment
            showAll()
        } else {
            showWritten(comment)
            show()
        }
    }

    private fun showWritten(comment: Comment) {
        written = null
        tree.addOwn(comment)
        target = comment.id
    }

    @Subscribe
    fun onFiltersChanged(event: FiltersChangedEvent) {
        if (event.saved !is PostFilter) {
            post.value?.let { readFilters(it.subredditNamePrefixed) }
        }
    }

    @Subscribe
    fun onBlockChanged(event: BlockChangedEvent) {
        if (event.block.kind == Block.Kind.USER) {
            if (event.isBlocked) blocked += event.block.id else blocked -= event.block.id
            tree.filterAgain()
            show()
        }
    }
}
