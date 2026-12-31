package eu.toldi.infinityforlemmy.account

import eu.toldi.infinityforlemmy.utils.LemmyUtils
import eu.toldi.infinityforlemmy.utils.MediaKind
import okhttp3.HttpUrl
import org.json.JSONObject
import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Lemmy 0.19.4 lists what somebody has uploaded, and deletes it with the token that it gave out for it. */
interface UploadedMediaAPI {
    @GET("api/v3/account/list_media")
    fun list(@Query("page") page: Int, @Query("limit") limit: Int): Call<String>

    @GET("pictrs/image/delete/{token}/{alias}")
    fun delete(@Path("token") token: String, @Path("alias") alias: String): Call<String>
}

/**
 * A picture or video on the user's instance.
 *
 * @property alias its name there, which is not that of the file that the user had
 * @property published when it was uploaded, in milliseconds
 */
data class UploadedImage(val alias: String, val deleteToken: String, val published: Long) {
    val isVideo get() = MediaKind.of(null, "https://lemmy.example/pictrs/image/$alias") == MediaKind.VIDEO

    fun url(instance: HttpUrl): String = instance.newBuilder("/pictrs/image/")!!.addPathSegment(alias).build().toString()

    companion object {
        /** How many a page of the list has. */
        const val LIMIT = 50

        /** Reads a ListMediaResponse. */
        @JvmStatic
        fun parse(json: JSONObject): List<UploadedImage> {
            val rows = json.optJSONArray("images") ?: return emptyList()
            return (0 until rows.length()).map { rows.getJSONObject(it).getJSONObject("local_image") }.map {
                UploadedImage(it.getString("pictrs_alias"), it.getString("pictrs_delete_token"),
                    LemmyUtils.dateStringToMills(it.getString("published")))
            }
        }
    }
}
