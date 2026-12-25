package eu.toldi.infinityforlemmy.composer

import android.os.Handler
import android.os.Looper
import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.subreddit.ParseSubredditData
import eu.toldi.infinityforlemmy.subreddit.SubredditData
import eu.toldi.infinityforlemmy.user.ParseUserData
import eu.toldi.infinityforlemmy.user.UserData
import eu.toldi.infinityforlemmy.utils.TypedName
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Retrofit
import java.util.Locale

/** Searches for the name that is being typed, once typing pauses: Lemmy allows only a few searches a minute. */
class NameSearch<T> private constructor(
    private val type: String,
    private val read: ApiCall.Reader<List<T>>,
    private val nameOf: (T) -> String,
    private val listener: Listener<T>,
) {
    fun interface Listener<T> {
        /** Takes what fits the present text; nothing when it is empty. */
        fun onFound(found: List<@JvmSuppressWildcards T>)
    }

    /** Searches for whatever is typed into this field. */
    fun attach(field: EditText, clients: RetrofitHolder, token: String?) {
        field.doAfterTextChanged { text -> look(clients.retrofit, token, TypedName.read(text.toString())?.fullName ?: text.toString()) }
    }

    private val main = Handler(Looper.getMainLooper())
    private var request: Call<String>? = null

    /** @param typed the beginning of a name, also of a full one like "name@host", without a sign */
    fun look(client: Retrofit, token: String?, typed: String) {
        stop()
        val name = typed.trim().lowercase(Locale.ROOT)
        if (name.isEmpty()) {
            listener.onFound(emptyList())
        } else {
            main.postDelayed({ search(client, token, name) }, TYPING_PAUSE_MILLIS)
        }
    }

    fun stop() {
        main.removeCallbacksAndMessages(null)
        request?.cancel()
        request = null
    }

    private fun search(client: Retrofit, token: String?, name: String) {
        // The search knows only names and titles, so a host narrows its results here.
        val at = name.indexOf('@')
        val call = client.create(LemmyAPI::class.java).search(if (at > 0) name.substring(0, at) else name,
            null, null, null, type, "TopAll", "All", 1, if (at > 0) 50 else 10, token)
        request = call
        ApiCall.start(call, { body -> read.read(body).filter { at <= 0 || nameOf(it).lowercase(Locale.ROOT).startsWith(name) } },
            object : ApiCall.Listener<List<T>> {
                override fun onSuccess(result: List<T>) {
                    if (request === call) {
                        listener.onFound(result)
                    }
                }

                // The name can still be typed without help.
                override fun onFailure(failure: LoadFailure) = Unit
            })
    }

    companion object {
        private const val TYPING_PAUSE_MILLIS = 500L

        @JvmStatic
        fun communities(isNsfwWanted: Boolean, listener: Listener<SubredditData>) =
            NameSearch("Communities", { ParseSubredditData.readCommunities(it, isNsfwWanted) }, SubredditData::getFullName, listener)

        @JvmStatic
        fun people(listener: Listener<UserData>) = NameSearch("Users", { body ->
            val views = JSONObject(body).getJSONArray("users")
            (0 until views.length()).map { ParseUserData.readPerson(views.getJSONObject(it)) }
        }, UserData::getFullName, listener)
    }
}
