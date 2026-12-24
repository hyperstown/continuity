package eu.toldi.infinityforlemmy.fragments

import com.bumptech.glide.RequestManager
import eu.toldi.infinityforlemmy.AppComponent
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.SortType
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.ListingViewModel
import eu.toldi.infinityforlemmy.bottomsheetfragments.SortTypeBottomSheetFragment
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.row.CommentListAdapter
import eu.toldi.infinityforlemmy.comment.row.CommentRows
import eu.toldi.infinityforlemmy.comment.row.ListedComment
import eu.toldi.infinityforlemmy.post.PostFeed
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils

/** Somebody's comments, the account's saved or voted ones, or the results of a search. */
class CommentsListingFragment : CommentPlacesFragment<ListedComment>() {
    companion object {
        /** The full name of the person whose comments to show. */
        const val EXTRA_USERNAME = "EN"
        const val EXTRA_SEARCH_QUERY = "ESQ"
        /** In a search: the community to search in, as name@host. */
        const val EXTRA_SEARCH_COMMUNITY = "ESC"
        /** In a search: the id of the person whose comments to search. */
        const val EXTRA_SEARCH_CREATOR_ID = "ESCI"
        /** Which of the account's lists to show: [PostFeed.SAVED], [PostFeed.UPVOTED] or [PostFeed.DOWNVOTED]. */
        const val EXTRA_ACCOUNT_LIST = "list"

        private const val PAGE_SIZE = 25
    }

    private val query: String? get() = requireArguments().getString(EXTRA_SEARCH_QUERY)
    private val accountList: String? get() = requireArguments().getString(EXTRA_ACCOUNT_LIST)

    override val place get() = if (query == null && accountList == null) CommentRows.Place.PERSON else CommentRows.Place.LIST

    override fun inject(component: AppComponent) = component.inject(this)

    override fun createModel(sortType: SortType): ListingViewModel<ListedComment> = ListingViewModel.of(this, createRequest(), "comments",
        { ListedComment(Comment.read(it)) }, sortType)

    private fun createRequest(): ListingViewModel.Request {
        val api = retrofit.retrofit.create(LemmyAPI::class.java)
        val token = accessToken
        val list = accountList
        val query = query
        if (list != null) {
            fun chosen(name: String) = if (list == name) true else null
            return ListingViewModel.Request { sort, page ->
                api.getAccountComments("All", sort, page, PAGE_SIZE, chosen(PostFeed.SAVED), chosen(PostFeed.UPVOTED),
                    chosen(PostFeed.DOWNVOTED), token)
            }
        }
        if (query != null) {
            val community = requireArguments().getString(EXTRA_SEARCH_COMMUNITY)
            val creator = requireArguments().getInt(EXTRA_SEARCH_CREATOR_ID).takeIf { it != 0 }
            return ListingViewModel.Request { sort, page ->
                api.search(query, null, community, creator, "Comments", sort, "All", page, PAGE_SIZE, token)
            }
        }
        val person = requireArguments().getString(EXTRA_USERNAME)
        return ListingViewModel.Request { sort, page -> api.getUserComments(person, sort, page, PAGE_SIZE, token) }
    }

    override fun createAdapter(rows: CommentRows, glide: RequestManager, retryLoadingMore: Runnable) = CommentListAdapter(rows, retryLoadingMore)

    /** Saved and voted comments are always sorted by time: their screens offer no choice. */
    override fun getSortTypeKey(): String? = when {
        query != null -> SharedPreferencesUtils.SORT_TYPE_SEARCH_COMMENT
        accountList != null -> null
        else -> SharedPreferencesUtils.SORT_TYPE_USER_COMMENT
    }

    override fun getDefaultSortType() = if (query != null) SortType.Type.TOP_ALL else SortType.Type.NEW

    override fun getSortTypeChoice() =
        if (query != null) SortTypeBottomSheetFragment.Choice.FEED else SortTypeBottomSheetFragment.Choice.PERSON

    override fun getEmptyText() = R.string.no_comments

    override fun getFailureText() = R.string.load_comments_failed
}
