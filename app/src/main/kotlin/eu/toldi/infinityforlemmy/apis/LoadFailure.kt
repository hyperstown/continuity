package eu.toldi.infinityforlemmy.apis

import android.content.Context
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.utils.LemmyFormModel
import retrofit2.Response
import java.io.IOException

/** A request that failed: with the instance's answer, such as 400 "couldnt_get_posts", or without one ([status] 0). */
open class LoadFailure @JvmOverloads constructor(val status: Int, val reason: String?, cause: Throwable? = null) :
    Exception("HTTP $status" + (reason?.let { ": $it" } ?: ""), cause) {

    /** The reason for the user, in their language where the app knows the instance's error code. */
    open fun describe(context: Context): String = when {
        cause is IOException -> context.getString(R.string.instance_unreachable)
        reason == null && status in 200..299 -> context.getString(R.string.instance_answer_unreadable)
        else -> LemmyFormModel.describe(context, LemmyFormModel.Message(detail = reason, status = status))
    }

    companion object {
        /** Reads and closes the error body of [response]. */
        @JvmStatic
        fun from(response: Response<*>): LoadFailure =
            LoadFailure(response.code(), LemmyFormModel.errorCode(response.errorBody()?.use { it.string() }))
    }
}
