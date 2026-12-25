package eu.toldi.infinityforlemmy.apis

import retrofit2.Call
import retrofit2.http.GET

/** Knows most instances of Lemmy. */
interface LemmyVerseAPI {
    @GET("/data/instance.min.json")
    fun getInstances(): Call<String>
}
