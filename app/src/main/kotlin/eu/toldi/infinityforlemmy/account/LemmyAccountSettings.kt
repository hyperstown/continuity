package eu.toldi.infinityforlemmy.account

import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.PUT

/** Lemmy 0.19 endpoints for the signed-in user's own account. */
interface AccountSettingsAPI {
    @Headers("Content-Type: application/json")
    @PUT("api/v3/user/save_user_settings")
    fun save(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @Headers("Content-Type: application/json")
    @PUT("api/v3/user/change_password")
    fun changePassword(@Body form: Map<String, String>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/user/delete_account")
    fun deleteAccount(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/user/totp/generate")
    fun generateTotp(@Body form: Map<String, String>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/user/totp/update")
    fun updateTotp(@Body form: Map<String, @JvmSuppressWildcards Any>): Call<String>

    @GET("api/v3/user/export_settings")
    fun exportSettings(): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/user/import_settings")
    fun importSettings(@Body settings: okhttp3.RequestBody): Call<String>

    /** Invalidates the token used for this request (Lemmy 0.19). */
    @Headers("Content-Type: application/json")
    @POST("api/v3/user/logout")
    fun logout(@Body form: Map<String, String>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/user/password_reset")
    fun passwordReset(@Body form: Map<String, String>): Call<String>

    @Headers("Content-Type: application/json")
    @POST("api/v3/user/resend_verification_email")
    fun resendVerificationEmail(@Body form: Map<String, String>): Call<String>
}

/** Whether Lemmy takes a new password of this length. */
fun isPasswordLengthAllowed(password: CharSequence) = Character.codePointCount(password, 0, password.length) in 10..60

data class LemmyLanguage(val id: Int, val code: String, val name: String)

/**
 * The account settings Lemmy 0.19 keeps for the signed-in user, as returned in GetSite's my_user
 * and accepted by SaveUserSettings.
 */
data class LemmyAccountSettings(
    val name: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatar: String = "",
    val banner: String = "",
    val matrixUserId: String = "",
    val email: String = "",
    val botAccount: Boolean = false,
    val showNsfw: Boolean = false,
    val blurNsfw: Boolean = true,
    val showBotAccounts: Boolean = true,
    val showReadPosts: Boolean = true,
    val showScores: Boolean = true,
    val showAvatars: Boolean = true,
    val sendNotificationsToEmail: Boolean = false,
    val defaultSortType: String = "Active",
    val defaultListingType: String = "Local",
    val discussionLanguages: List<Int> = emptyList(),
    val totpEnabled: Boolean = false,
    val emailVerified: Boolean = false,
) {
    /**
     * The SaveUserSettings fields that differ from [saved]. Lemmy clears an optional text field
     * or image when it receives an empty string, so cleared values are sent as "".
     */
    fun changesFrom(saved: LemmyAccountSettings): Map<String, Any> = buildMap {
        fun text(key: String, value: String, old: String) {
            if (value.trim() != old.trim()) put(key, value.trim())
        }
        fun flag(key: String, value: Boolean, old: Boolean) {
            if (value != old) put(key, value)
        }
        text("display_name", displayName, saved.displayName)
        text("bio", bio, saved.bio)
        text("avatar", avatar, saved.avatar)
        text("banner", banner, saved.banner)
        text("matrix_user_id", matrixUserId, saved.matrixUserId)
        text("email", email, saved.email)
        flag("bot_account", botAccount, saved.botAccount)
        flag("show_nsfw", showNsfw, saved.showNsfw)
        flag("blur_nsfw", blurNsfw, saved.blurNsfw)
        flag("show_bot_accounts", showBotAccounts, saved.showBotAccounts)
        flag("show_read_posts", showReadPosts, saved.showReadPosts)
        flag("show_scores", showScores, saved.showScores)
        flag("show_avatars", showAvatars, saved.showAvatars)
        flag("send_notifications_to_email", sendNotificationsToEmail, saved.sendNotificationsToEmail)
        if (defaultSortType != saved.defaultSortType) put("default_sort_type", defaultSortType)
        if (defaultListingType != saved.defaultListingType) put("default_listing_type", defaultListingType)
        if (discussionLanguages.toSet() != saved.discussionLanguages.toSet()) {
            put("discussion_languages", discussionLanguages.distinct().sorted())
        }
    }

    companion object {
        /** SortType values accepted by Lemmy 0.19, in the order the web UI lists them. */
        val SORT_TYPES = listOf("Active", "Hot", "New", "Old", "Scaled", "Controversial", "MostComments",
            "NewComments", "TopHour", "TopSixHour", "TopTwelveHour", "TopDay", "TopWeek", "TopMonth",
            "TopThreeMonths", "TopSixMonths", "TopNineMonths", "TopYear", "TopAll")
        val LISTING_TYPES = listOf("All", "Local", "Subscribed")

        /** Reads the signed-in user's settings from a GetSite response, or null for a guest. */
        @JvmStatic
        fun parse(site: JSONObject): LemmyAccountSettings? {
            val user = site.optJSONObject("my_user") ?: return null
            val view = user.getJSONObject("local_user_view")
            val person = view.getJSONObject("person")
            val local = view.getJSONObject("local_user")
            fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
            return LemmyAccountSettings(
                name = person.optString("name"),
                displayName = person.text("display_name"),
                bio = person.text("bio"),
                avatar = person.text("avatar"),
                banner = person.text("banner"),
                matrixUserId = person.text("matrix_user_id"),
                email = local.text("email"),
                botAccount = person.optBoolean("bot_account"),
                showNsfw = local.optBoolean("show_nsfw"),
                blurNsfw = local.optBoolean("blur_nsfw", true),
                showBotAccounts = local.optBoolean("show_bot_accounts", true),
                showReadPosts = local.optBoolean("show_read_posts", true),
                showScores = local.optBoolean("show_scores", true),
                showAvatars = local.optBoolean("show_avatars", true),
                sendNotificationsToEmail = local.optBoolean("send_notifications_to_email"),
                defaultSortType = local.optString("default_sort_type", "Active"),
                defaultListingType = local.optString("default_listing_type", "Local"),
                discussionLanguages = user.optJSONArray("discussion_languages").ints(),
                totpEnabled = local.optBoolean("totp_2fa_enabled"),
                emailVerified = local.optBoolean("email_verified"),
            )
        }

        /** Every language the instance knows, from GetSite's all_languages. */
        @JvmStatic
        fun languages(site: JSONObject): List<LemmyLanguage> {
            val rows = site.optJSONArray("all_languages") ?: return emptyList()
            return (0 until rows.length()).map { rows.getJSONObject(it) }
                .map { LemmyLanguage(it.getInt("id"), it.optString("code"), it.optString("name")) }
        }

        /** The languages that the instance allows in its communities. */
        @JvmStatic
        fun allowedLanguages(site: JSONObject): List<LemmyLanguage> {
            val allowed = site.optJSONArray("discussion_languages").ints()
            return languages(site).filter { allowed.isEmpty() || it.id in allowed }
        }

        private fun JSONArray?.ints(): List<Int> =
            if (this == null) emptyList() else (0 until length()).map { getInt(it) }
    }
}
