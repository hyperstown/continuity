package eu.toldi.infinityforlemmy.moderation

import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONObject
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ModerationAPI {
    @GET("api/v3/modlog")
    fun log(@Query("community_id") community: Int?, @Query("page") page: Int, @Query("limit") limit: Int,
            @Query("type_") action: String?, @Query("post_id") post: Int?, @Query("comment_id") comment: Int?): Call<String>

    @POST("api/v3/{kind}/{action}")
    fun moderate(@Path("kind") kind: String, @Path("action") action: String,
                 @Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @GET("api/v3/{kind}/report/list")
    fun reports(@Path("kind") kind: String, @Query("community_id") community: Int?,
                @Query("unresolved_only") unresolved: Boolean, @Query("page") page: Int, @Query("limit") limit: Int): Call<String>

    @PUT("api/v3/{kind}/report/resolve")
    fun resolve(@Path("kind") kind: String, @Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @GET("api/v3/admin/registration_application/list")
    fun applications(@Query("unread_only") unread: Boolean, @Query("page") page: Int, @Query("limit") limit: Int): Call<String>

    @PUT("api/v3/admin/registration_application/approve")
    fun decideApplication(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    /** Lists who voted on a post or comment. Lemmy 0.19 allows this for admins, and for moderators from 0.19.4. */
    @GET("api/v3/{kind}/like/list")
    fun votes(@Path("kind") kind: String, @Query("post_id") post: Int?, @Query("comment_id") comment: Int?,
              @Query("page") page: Int, @Query("limit") limit: Int): Call<String>
}

data class Vote(val voter: String, val score: Int)

object Votes {
    const val LIMIT = 50

    /** Reads a ListPostLikesResponse or ListCommentLikesResponse. */
    @JvmStatic
    fun parse(json: JSONObject, kind: String): List<Vote> {
        val rows = json.optJSONArray(kind + "_likes") ?: return emptyList()
        return (0 until rows.length()).map { rows.getJSONObject(it) }.map {
            Vote(LemmyUtils.actorID2FullName(it.getJSONObject("creator").getString("actor_id")), it.getInt("score"))
        }
    }
}

data class ModerationEntry(val title: String, val detail: String, val timestamp: Long,
                           val post: Int?, val comment: Int?, val report: Int?, val resolved: Boolean)

data class ModerationPage(val entries: List<ModerationEntry>, val hasMore: Boolean) {
    companion object {
        const val LIMIT = 20

        fun reports(json: JSONObject, kind: String): ModerationPage {
            val rows = json.getJSONArray(kind + "_reports")
            val entries = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val report = row.getJSONObject(kind + "_report")
                val content = when (kind) {
                    "post" -> report.getString("original_post_name")
                    "comment" -> report.getString("original_comment_text")
                    else -> report.getString("original_pm_text")
                }
                val author = row.optJSONObject("creator")?.optString("name").orEmpty()
                val reason = report.getString("reason")
                ModerationEntry(content, listOf(author, reason).filter(String::isNotBlank).joinToString("\n"),
                    LemmyUtils.dateStringToMills(report.getString("published")), row.optJSONObject("post")?.getInt("id"),
                    row.optJSONObject("comment")?.getInt("id"), report.getInt("id"), report.getBoolean("resolved"))
            }
            return ModerationPage(entries, rows.length() >= LIMIT)
        }

        /** Reads a BannedPersonsResponse. The entry's report id is the person id, used to unban them. */
        fun banned(json: JSONObject): ModerationPage {
            val rows = json.getJSONArray("banned")
            val entries = (0 until rows.length()).map { rows.getJSONObject(it).getJSONObject("person") }.map { person ->
                val expires = if (person.isNull("ban_expires")) 0L else LemmyUtils.dateStringToMills(person.getString("ban_expires"))
                ModerationEntry(LemmyUtils.actorID2FullName(person.getString("actor_id")), "", expires, null, null,
                    person.getInt("id"), false)
            }
            return ModerationPage(entries, false)
        }

        /** Reads a ListRegistrationApplicationsResponse. An application is resolved once an admin decided it. */
        fun applications(json: JSONObject): ModerationPage {
            val rows = json.getJSONArray("registration_applications")
            val entries = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val application = row.getJSONObject("registration_application")
                val creator = row.getJSONObject("creator")
                val email = row.optJSONObject("creator_local_user")?.let { if (it.isNull("email")) "" else it.optString("email") }.orEmpty()
                val decided = !application.isNull("admin_id")
                val denial = if (application.isNull("deny_reason")) "" else application.optString("deny_reason")
                ModerationEntry(LemmyUtils.actorID2FullName(creator.getString("actor_id")),
                    listOf(application.optString("answer"), email, denial).filter(String::isNotBlank).joinToString("\n"),
                    LemmyUtils.dateStringToMills(application.getString("published")), null, null,
                    application.getInt("id"), decided)
            }
            return ModerationPage(entries, rows.length() >= LIMIT)
        }

        fun log(json: JSONObject): ModerationPage {
            val entries = mutableListOf<ModerationEntry>()
            var more = false
            for (category in json.keys()) {
                val rows = json.optJSONArray(category) ?: continue
                more = more || rows.length() >= LIMIT
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val actionKey = row.keys().asSequence().firstOrNull {
                        (it.startsWith("mod_") || it.startsWith("admin_")) && row.optJSONObject(it) != null
                    } ?: continue
                    val action = row.getJSONObject(actionKey)
                    val subject = listOf("post" to "name", "comment" to "content", "other_person" to "name",
                        "community" to "name", "instance" to "domain").mapNotNull { (key, field) ->
                        row.optJSONObject(key)?.optString(field)?.takeIf(String::isNotBlank)
                    }
                    val details = mutableListOf<String>()
                    details.addAll(subject)
                    val moderator = row.optJSONObject("moderator") ?: row.optJSONObject("admin")
                    moderator?.optString("name")?.takeIf(String::isNotBlank)?.let(details::add)
                    if (!action.isNull("reason")) details.add(action.getString("reason"))
                    val label = when (actionKey) {
                        "mod_remove_post", "mod_remove_comment", "mod_remove_community" ->
                            if (action.optBoolean("removed", true)) "Removed" else "Restored"
                        "mod_lock_post" -> if (action.optBoolean("locked", true)) "Locked post" else "Unlocked post"
                        "mod_feature_post" -> if (action.optBoolean("featured", true)) "Featured post" else "Unfeatured post"
                        "mod_ban", "mod_ban_from_community" -> if (action.optBoolean("banned", true)) "Banned user" else "Unbanned user"
                        "mod_add", "mod_add_community" -> if (action.optBoolean("removed")) "Removed role" else "Granted role"
                        else -> actionKey.removePrefix("mod_").removePrefix("admin_").replace('_', ' ').replaceFirstChar { it.uppercase() }
                    }
                    entries.add(ModerationEntry(label, details.joinToString("\n"),
                        LemmyUtils.dateStringToMills(action.optString("when_", action.optString("published"))),
                        row.optJSONObject("post")?.optInt("id"), row.optJSONObject("comment")?.optInt("id"),
                        null, false))
                }
            }
            return ModerationPage(entries.sortedByDescending { it.timestamp }, more)
        }
    }
}
