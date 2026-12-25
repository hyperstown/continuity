package eu.toldi.infinityforlemmy.moderation

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** What Lemmy offers to moderators and administrators, and the log of what they do, which everybody can read. */
interface ModerationAPI {
    /** @param type one of [LogAction.type], or null for all of them */
    @GET("api/v3/modlog")
    fun log(@Query("community_id") community: Int?, @Query("post_id") post: Int?, @Query("comment_id") comment: Int?,
            @Query("other_person_id") person: Int?, @Query("type_") type: String?,
            @Query("page") page: Int, @Query("limit") limit: Int): Call<String>

    @GET("api/v3/user/report_count")
    fun countReports(): Call<String>

    @GET("api/v3/admin/registration_application/count")
    fun countApplications(): Call<String>

    /** @param kind "post", "comment" or "private_message" */
    @GET("api/v3/{kind}/report/list")
    fun reports(@Path("kind") kind: String, @Query("community_id") community: Int?, @Query("unresolved_only") areOpen: Boolean,
                @Query("page") page: Int, @Query("limit") limit: Int): Call<String>

    @PUT("api/v3/{kind}/report/resolve")
    fun resolve(@Path("kind") kind: String, @Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @GET("api/v3/admin/registration_application/list")
    fun applications(@Query("unread_only") areOpen: Boolean, @Query("page") page: Int, @Query("limit") limit: Int): Call<String>

    @PUT("api/v3/admin/registration_application/approve")
    fun decide(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @GET("api/v3/user/banned")
    fun banned(): Call<String>

    /**
     * Who voted on a post or a comment. Lemmy tells administrators, and since 0.19.4 also moderators.
     *
     * @param kind "post" or "comment"
     */
    @GET("api/v3/{kind}/like/list")
    fun votes(@Path("kind") kind: String, @Query("post_id") post: Int?, @Query("comment_id") comment: Int?,
              @Query("page") page: Int, @Query("limit") limit: Int): Call<String>

    /** Does something to a post, a comment or a person, see [ModerationRequest]. */
    @POST("api/v3/{path}")
    fun change(@Path("path", encoded = true) path: String, @Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>
}
