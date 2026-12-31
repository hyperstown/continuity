package eu.toldi.infinityforlemmy.site

import androidx.annotation.MainThread
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import eu.toldi.infinityforlemmy.account.LemmyAccountSettings
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.LoadFailure
import org.json.JSONObject
import retrofit2.Retrofit

/** What the numbers mean that instances have for languages. This hardly ever changes, so each instance is asked only once. */
object LanguageNames {
    /** Stands for posts and comments that do not say in which language they are. */
    const val UNDETERMINED = 0

    /** By the instance's address. Nothing is there yet while it is being asked, and no names are there if that has failed. */
    private val instances = mutableMapOf<String, MutableLiveData<Map<Int, String>>>()

    /** The names by their numbers, or none if the instance does not answer; it is asked again the next time then. */
    @MainThread
    fun of(retrofit: Retrofit): LiveData<Map<Int, String>> {
        val address = retrofit.baseUrl().toString()
        val known = instances[address]
        if (known != null && known.value?.isEmpty() != true) {
            return known
        }
        val names = known ?: MutableLiveData<Map<Int, String>>().also { instances[address] = it }
        ApiCall.start(retrofit.create(LemmyAPI::class.java).getSiteInfo(null), { body ->
            LemmyAccountSettings.languages(JSONObject(body)).associate { it.id to it.name }
        }, object : ApiCall.Listener<Map<Int, String>> {
            override fun onSuccess(result: Map<Int, String>) {
                names.value = result
            }

            override fun onFailure(failure: LoadFailure) {
                names.value = emptyMap()
            }
        })
        return names
    }

    /** The names in the order of the instance. What is not a language comes last. */
    @JvmStatic
    fun list(languages: List<Int>, names: Map<Int, String>): String =
        languages.sortedBy { it == UNDETERMINED }.mapNotNull(names::get).joinToString()
}
