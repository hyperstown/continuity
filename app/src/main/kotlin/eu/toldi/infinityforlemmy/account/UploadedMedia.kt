package eu.toldi.infinityforlemmy.account

import eu.toldi.infinityforlemmy.utils.LemmyUtils
import okhttp3.HttpUrl
import org.json.JSONObject
import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Lemmy 0.19.4 lists a user's uploads; pict-rs deletes one with the token returned at upload. */
interface UploadedMediaAPI {
    @GET("api/v3/account/list_media")
    fun list(@Query("page") page: Int, @Query("limit") limit: Int): Call<String>

    @GET("pictrs/image/delete/{token}/{alias}")
    fun delete(@Path("token") token: String, @Path("alias") alias: String): Call<String>
}

data class UploadedImage(val alias: String, val deleteToken: String, val published: Long) {
    fun url(instance: HttpUrl): String = instance.newBuilder("/pictrs/image/")!!.addPathSegment(alias).build().toString()

    companion object {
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
