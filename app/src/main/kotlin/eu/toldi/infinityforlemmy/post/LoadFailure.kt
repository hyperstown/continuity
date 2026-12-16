package eu.toldi.infinityforlemmy.post

import eu.toldi.infinityforlemmy.utils.LemmyFormModel
import retrofit2.Response

/** A failed Lemmy request, with the HTTP status and Lemmy's error code (such as "couldnt_find_community"). */
class LoadFailure(val status: Int, val reason: String?) :
    Exception("HTTP $status" + (reason?.let { ": $it" } ?: "")) {

    companion object {
        /** Reads and closes the error body of [response]. */
        @JvmStatic
        fun from(response: Response<*>): LoadFailure =
            LoadFailure(response.code(), LemmyFormModel.errorCode(response.errorBody()?.use { it.string() }))
    }
}
