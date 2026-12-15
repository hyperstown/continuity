package eu.toldi.infinityforlemmy.community

import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query

/** Lemmy 0.19 endpoints for creating and running a community. */
interface CommunityManagementAPI {
    @GET("api/v3/community")
    fun community(@Query("id") id: Int): Call<String>

    @GET("api/v3/site")
    fun site(): Call<String>

    @GET("api/v3/user")
    fun person(@Query("username") name: String, @Query("limit") limit: Int): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/community")
    fun create(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @Headers("Content-Type: application/json")
    @PUT("api/v3/community")
    fun edit(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/community/mod")
    fun moderator(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/community/transfer")
    fun transfer(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/community/delete")
    fun delete(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>
}

data class CommunityModerator(val id: Int, val name: String, val qualifiedName: String)

/** A community's editable settings, as GetCommunity returns them and Create/EditCommunity accept them. */
data class CommunityForm(
    val id: Int = 0,
    val name: String = "",
    val title: String = "",
    val description: String = "",
    val icon: String = "",
    val banner: String = "",
    val nsfw: Boolean = false,
    val postingRestrictedToMods: Boolean = false,
    /** Lemmy 0.19.4 added visibility. Null when the instance does not report it. */
    val localOnly: Boolean? = null,
    val languages: List<Int> = emptyList(),
    val deleted: Boolean = false,
) {
    /** A CreateCommunity request. Lemmy requires a lowercase name of letters, digits and underscores. */
    fun createForm(): Map<String, Any> = buildMap {
        put("name", name.trim())
        put("title", title.trim())
        if (description.isNotBlank()) put("description", description.trim())
        if (icon.isNotBlank()) put("icon", icon)
        if (banner.isNotBlank()) put("banner", banner)
        put("nsfw", nsfw)
        put("posting_restricted_to_mods", postingRestrictedToMods)
        if (languages.isNotEmpty()) put("discussion_languages", languages.distinct().sorted())
        localOnly?.let { put("visibility", if (it) "LocalOnly" else "Public") }
    }

    /** An EditCommunity request with only the fields that differ from [saved]. Empty strings clear a field. */
    fun editForm(saved: CommunityForm): Map<String, Any> = buildMap {
        fun text(key: String, value: String, old: String) {
            if (value.trim() != old.trim()) put(key, value.trim())
        }
        text("title", title, saved.title)
        text("description", description, saved.description)
        text("icon", icon, saved.icon)
        text("banner", banner, saved.banner)
        if (nsfw != saved.nsfw) put("nsfw", nsfw)
        if (postingRestrictedToMods != saved.postingRestrictedToMods) put("posting_restricted_to_mods", postingRestrictedToMods)
        if (languages.toSet() != saved.languages.toSet()) put("discussion_languages", languages.distinct().sorted())
        if (localOnly != null && localOnly != saved.localOnly) put("visibility", if (localOnly) "LocalOnly" else "Public")
        if (isNotEmpty()) put("community_id", saved.id)
    }

    companion object {
        private val NAME = Regex("^[a-z0-9_]{3,}$")

        @JvmStatic
        fun validName(name: String) = NAME.matches(name.trim())

        /** Reads a GetCommunityResponse. */
        @JvmStatic
        fun parse(response: JSONObject): CommunityForm {
            val community = response.getJSONObject("community_view").getJSONObject("community")
            fun text(key: String) = if (community.isNull(key)) "" else community.optString(key)
            return CommunityForm(
                id = community.getInt("id"),
                name = community.getString("name"),
                title = community.getString("title"),
                description = text("description"),
                icon = text("icon"),
                banner = text("banner"),
                nsfw = community.optBoolean("nsfw"),
                postingRestrictedToMods = community.optBoolean("posting_restricted_to_mods"),
                localOnly = if (community.has("visibility")) community.getString("visibility") == "LocalOnly" else null,
                languages = response.optJSONArray("discussion_languages").ints(),
                deleted = community.optBoolean("deleted"),
            )
        }

        /** The community's moderators in rank order. The first one is the top moderator. */
        @JvmStatic
        fun moderators(response: JSONObject): List<CommunityModerator> {
            val rows = response.optJSONArray("moderators") ?: return emptyList()
            return (0 until rows.length()).map { rows.getJSONObject(it).getJSONObject("moderator") }.map {
                CommunityModerator(it.getInt("id"), it.getString("name"), LemmyUtils.actorID2FullName(it.getString("actor_id")))
            }
        }

        private fun JSONArray?.ints(): List<Int> = if (this == null) emptyList() else (0 until length()).map { getInt(it) }
    }
}
