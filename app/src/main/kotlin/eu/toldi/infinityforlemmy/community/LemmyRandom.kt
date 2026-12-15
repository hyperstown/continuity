package eu.toldi.infinityforlemmy.community

import android.os.Handler
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.Executor
import kotlin.random.Random

interface RandomContentAPI {
    @GET("api/v3/site")
    fun site(): Call<String>

    @GET("api/v3/community/list")
    fun communities(@Query("type_") type: String, @Query("sort") sort: String, @Query("page") page: Int,
                    @Query("limit") limit: Int, @Query("show_nsfw") showNsfw: Boolean): Call<String>

    @GET("api/v3/post/list")
    fun posts(@Query("type_") type: String, @Query("sort") sort: String, @Query("page") page: Int,
              @Query("limit") limit: Int): Call<String>
}

/**
 * Picks a random community or post. Lemmy 0.19 has no random endpoint, so this samples the
 * instance's community list using its community count, and samples top posts for a random post.
 */
class LemmyRandom(private val api: RandomContentAPI, private val random: Random = Random.Default) {
    interface Listener {
        fun community(qualifiedName: String)
        fun post(id: Int)
        fun failed()
    }

    fun community(nsfwOnly: Boolean): String {
        if (!nsfwOnly) {
            val count = JSONObject(body(api.site())).optJSONObject("site_view")?.optJSONObject("counts")
                ?.optInt("communities") ?: 0
            if (count > 0) {
                val page = random.nextInt(count) + 1
                pick(JSONObject(body(api.communities("All", "Active", page, 1, false))).optJSONArray("communities"), false)
                    ?.let { return it }
            }
        }
        for (attempt in 0 until 3) {
            val page = random.nextInt(if (attempt == 0) 10 else 2) + 1
            pick(JSONObject(body(api.communities("All", "TopMonth", page, PAGE, nsfwOnly))).optJSONArray("communities"), nsfwOnly)
                ?.let { return it }
        }
        throw IOException("No community matched.")
    }

    fun post(nsfwOnly: Boolean): Int {
        for (attempt in 0 until 3) {
            val sort = SORTS[random.nextInt(SORTS.size)]
            val page = random.nextInt(if (attempt == 0) 10 else 2) + 1
            val posts = JSONObject(body(api.posts("All", sort, page, PAGE))).optJSONArray("posts") ?: continue
            val candidates = (0 until posts.length()).map { posts.getJSONObject(it).getJSONObject("post") }
                .filter { !nsfwOnly || it.optBoolean("nsfw") }
            if (candidates.isNotEmpty()) return candidates[random.nextInt(candidates.size)].getInt("id")
        }
        throw IOException("No post matched.")
    }

    private fun pick(rows: JSONArray?, nsfwOnly: Boolean): String? {
        if (rows == null) return null
        val candidates = (0 until rows.length()).map { rows.getJSONObject(it).getJSONObject("community") }
            .filter { !it.optBoolean("removed") && !it.optBoolean("deleted") && (!nsfwOnly || it.optBoolean("nsfw")) }
        if (candidates.isEmpty()) return null
        return LemmyUtils.actorID2FullName(candidates[random.nextInt(candidates.size)].getString("actor_id"))
    }

    private fun body(call: Call<String>): String {
        val response = call.execute()
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            response.errorBody()?.close()
            throw IOException("HTTP " + response.code())
        }
        return body
    }

    companion object {
        private const val PAGE = 50
        private val SORTS = listOf("TopAll", "TopYear", "TopSixMonths", "TopMonth", "TopWeek")

        @JvmStatic
        fun fetch(retrofit: Retrofit, post: Boolean, nsfwOnly: Boolean, executor: Executor, handler: Handler,
                  listener: Listener) {
            val picker = LemmyRandom(retrofit.create(RandomContentAPI::class.java))
            executor.execute {
                val result = runCatching<Any> { if (post) picker.post(nsfwOnly) else picker.community(nsfwOnly) }
                handler.post {
                    when (val value = result.getOrNull()) {
                        is Int -> listener.post(value)
                        is String -> listener.community(value)
                        else -> listener.failed()
                    }
                }
            }
        }
    }
}
