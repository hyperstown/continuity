package eu.toldi.infinityforlemmy.multicommunity

import androidx.paging.ListenableFuturePagingSource
import androidx.paging.PagingState
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import eu.toldi.infinityforlemmy.SortType
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.post.ParsePost
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher
import eu.toldi.infinityforlemmy.postfilter.PostFilter
import org.json.JSONObject
import retrofit2.HttpException
import java.util.ArrayDeque
import java.util.concurrent.Executor

class MulticommunityPagingSource(
    private val api: LemmyAPI,
    communities: List<String>,
    private val accessToken: String?,
    sortType: SortType,
    private val executor: Executor,
    private val postFilter: PostFilter,
    private val readPostList: List<String>,
    private val postEnricher: PostEnricher,
    private val hiddenIds: Set<String>
) : ListenableFuturePagingSource<Int, Post>() {
    private val sort = sortType.type
    private val order = when {
        sort == SortType.Type.OLD -> compareBy<Post> { it.postTimeMillis }
        sort.name.startsWith("TOP_") -> compareByDescending { it.score }
        sort == SortType.Type.MOST_COMMENTS -> compareByDescending { it.nComments }
        else -> compareByDescending { it.postTimeMillis }
    }.thenByDescending { it.id }

    private class Feed(val name: String, var page: Int = 1, var exhausted: Boolean = false) {
        val pending = ArrayDeque<Post>()
    }

    private val feeds = communities.filter { it.isNotBlank() }.distinct().map(::Feed)
    private val seen = mutableSetOf<Int>()

    override fun loadFuture(params: LoadParams<Int>): ListenableFuture<LoadResult<Int, Post>> {
        val emptyFeeds = feeds.filter { it.pending.isEmpty() && !it.exhausted }
        val requests = emptyFeeds.map { feed ->
            api.getPostsListenableFuture(null, sort.value, feed.page, PAGE_SIZE, null, feed.name, false, accessToken)
        }
        val page = Futures.transform(Futures.allAsList(requests), { responses ->
            // Parse the entire batch before advancing any cursor so a failed load can be retried.
            val batches = responses.map { response ->
                if (!response.isSuccessful) throw HttpException(response)
                val body = requireNotNull(response.body())
                val count = JSONObject(body).getJSONArray("posts").length()
                val posts = requireNotNull(ParsePost.parsePostsSync(body, -1, postFilter, readPostList, postEnricher))
                count to posts.filterNot { it.isHidden || it.id.toString() in hiddenIds }.sortedWith(order)
            }
            emptyFeeds.zip(batches).forEach { (feed, batch) ->
                feed.pending.addAll(batch.second)
                feed.exhausted = batch.first < PAGE_SIZE
                feed.page++
            }
            val result = mutableListOf<Post>()
            // Refill an exhausted buffer before choosing the next item across communities.
            while (result.size < PAGE_SIZE && feeds.none { it.pending.isEmpty() && !it.exhausted }) {
                val next = feeds.filter { it.pending.isNotEmpty() }.minWithOrNull { a, b ->
                    order.compare(a.pending.first, b.pending.first)
                } ?: break
                val post = next.pending.removeFirst()
                if (seen.add(post.id)) result.add(post)
            }
            val hasMore = feeds.any { !it.exhausted || it.pending.isNotEmpty() }
            val nextKey = if (hasMore) (params.key ?: 1) + 1 else null
            val loaded: LoadResult<Int, Post> = LoadResult.Page(result, null, nextKey)
            loaded
        }, executor)
        return Futures.catching(page, Exception::class.java, { error -> LoadResult.Error(error) }, executor)
    }

    override fun getRefreshKey(state: PagingState<Int, Post>): Int? = null

    private companion object { const val PAGE_SIZE = 25 }
}
