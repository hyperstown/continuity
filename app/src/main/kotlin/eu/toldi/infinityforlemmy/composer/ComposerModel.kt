package eu.toldi.infinityforlemmy.composer

import android.app.Application
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.account.Account
import eu.toldi.infinityforlemmy.account.LemmyAccountSettings
import eu.toldi.infinityforlemmy.account.LemmyLanguage
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.LoadFailure
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import java.util.concurrent.Executors

/** What has to outlive the turning of a composer's screen: who writes, the files on their way, and what is being sent. */
open class ComposerModel(application: Application) : AndroidViewModel(application) {
    enum class Purpose {
        /** A picture in the text. */
        TEXT,
        /** The picture or video that a post is about. */
        LINK,
    }

    /** A file on its way to the instance. */
    class Upload internal constructor(val file: Uri, val purpose: Purpose) {
        /** How much of it is through, or null if that cannot be told. */
        var percent: Int? = null
            internal set

        /** Why it did not arrive. */
        var failure: LoadFailure? = null
            internal set

        /** What became of it. */
        var media: UploadedMedia? = null
            internal set
    }

    /** Has to be set by the screen, each time it is made. */
    lateinit var clients: RetrofitHolder

    /** Who writes this, or null while that is not known. */
    val author = MutableLiveData<Account?>()

    /** The file that is being sent or that failed, or null without one. */
    val upload = MutableLiveData<Upload?>()

    /** The files that have arrived, until the screen puts them in their places. */
    val arrived = MutableLiveData<List<Upload>>(emptyList())

    val isSending = MutableLiveData(false)

    /** Whether the instance has it now. */
    val isSent = MutableLiveData(false)

    /** Something to tell the user once. */
    val message = MutableLiveData<String?>()

    /** The languages of the author's instance, or none while they are not known; those that the author reads come first. */
    val languages = MutableLiveData<List<LemmyLanguage>>(emptyList())

    /** The numbers of those that this instance allows. */
    var allowedLanguages = emptyList<Int>()
        private set

    /** Whether the user waits for them. */
    var isLanguageWanted = false
    private var languagesOf: String? = null

    /** Everything that was uploaded here. */
    val uploaded = mutableListOf<UploadedMedia>()

    private val main = Handler(Looper.getMainLooper())
    private val uploader = Executors.newSingleThreadExecutor()
    private val waiting = ArrayDeque<Upload>()
    private var current: MediaUpload? = null
    private var isGone = false

    /** The author's instance, with the author signed in. */
    protected fun client(): Retrofit? = author.value?.let { clients.forAccount(it.instance_url, it.accessToken) }

    fun upload(files: List<Uri>, purpose: Purpose) {
        files.mapTo(waiting) { Upload(it, purpose) }
        if (current == null) {
            uploadNext()
        }
    }

    /** Sends the file again that failed. */
    fun retryUpload() {
        upload.value?.takeIf { it.failure != null }?.let {
            waiting.addFirst(Upload(it.file, it.purpose))
            uploadNext()
        }
    }

    /** Gives up on the file that is being sent or that failed, and on all that wait for it. */
    fun cancelUpload() {
        waiting.clear()
        current?.cancel()
        current = null
        upload.value = null
    }

    private fun uploadNext() {
        val next = waiting.removeFirstOrNull()
        upload.value = next
        val account = author.value
        if (next == null || account == null) {
            return
        }
        val job = MediaUpload(getApplication(), client()!!, account.accessToken)
        current = job
        uploader.execute {
            val result = runCatching {
                job.send(next.file, next.purpose == Purpose.LINK) { percent ->
                    main.post {
                        next.percent = percent
                        if (upload.value === next) {
                            upload.value = next
                        }
                    }
                }
            }
            main.post { finish(next, job, result) }
        }
    }

    private fun finish(upload: Upload, job: MediaUpload, result: Result<UploadedMedia>) {
        val media = result.getOrNull()
        if (job.isCancelled) {
            media?.let(::remove)
            return
        }
        current = null
        if (media == null) {
            val failure = result.exceptionOrNull()
            upload.failure = failure as? LoadFailure ?: LoadFailure(0, null, failure)
            this.upload.value = upload
            return
        }
        upload.media = media
        uploaded += media
        arrived.value = arrived.value.orEmpty() + upload
        uploadNext()
    }

    /** Deletes the uploaded files that nobody will see from the instance, because [written] does not name them. */
    fun removeUnused(written: String) {
        uploaded.filter { it.address !in written }.forEach(::remove)
        uploaded.clear()
    }

    private fun remove(media: UploadedMedia) {
        // It is only a courtesy to the instance.
        media.removal.enqueue(object : Callback<String> {
            override fun onResponse(call: Call<String>, response: Response<String>) {
                response.errorBody()?.close()
            }

            override fun onFailure(call: Call<String>, t: Throwable) = Unit
        })
    }

    /** Asks for the languages, unless they are known or on their way. */
    fun loadLanguages() {
        val account = author.value ?: return
        val name = account.accountName
        if (languagesOf == name) {
            return
        }
        languagesOf = name
        languages.value = emptyList()
        ApiCall.start(api()!!.getSiteInfo(account.accessToken), { body ->
            val site = JSONObject(body)
            val own = site.optJSONObject("my_user")?.optJSONArray("discussion_languages") ?: JSONArray()
            // An account that never chose any reads all of them.
            val chosen = (0 until own.length()).map(own::getInt).takeIf { it.size < MANY }.orEmpty()
            LemmyAccountSettings.languages(site).sortedByDescending { it.id in chosen } to
                LemmyAccountSettings.allowedLanguages(site).map(LemmyLanguage::id)
        }, object : ApiCall.Listener<Pair<List<LemmyLanguage>, List<Int>>> {
            override fun onSuccess(result: Pair<List<LemmyLanguage>, List<Int>>) {
                if (languagesOf == name) {
                    allowedLanguages = result.second
                    languages.value = result.first
                }
            }

            override fun onFailure(failure: LoadFailure) {
                if (languagesOf != name) {
                    return
                }
                // The next look at them asks again.
                languagesOf = null
                if (isLanguageWanted) {
                    isLanguageWanted = false
                    tell(getApplication<Application>().getString(R.string.composer_language_unavailable))
                }
            }
        })
    }

    /**
     * Sends a request, which goes on when the user leaves the screen.
     *
     * @param failureText what to say if it fails, or 0 for the reason
     * @param onSuccess is also called without a screen
     */
    protected fun <T> send(call: Call<String>, reader: ApiCall.Reader<T>, @StringRes failureText: Int = 0, onSuccess: (T) -> Unit) {
        isSending.value = true
        ApiCall.start(call, reader, object : ApiCall.Listener<T> {
            override fun onSuccess(result: T) {
                isSending.value = false
                onSuccess(result)
            }

            override fun onFailure(failure: LoadFailure) {
                isSending.value = false
                val app = getApplication<Application>()
                tell(if (failureText == 0) failure.describe(app) else app.getString(failureText))
            }
        })
    }

    protected fun tell(text: String) {
        if (isGone) {
            Toast.makeText(getApplication(), text, Toast.LENGTH_LONG).show()
        } else {
            message.value = text
        }
    }

    /**
     * Has to be called once the instance has what was written.
     *
     * @param written everything that can name an uploaded file
     * @param draft the key of the draft that is not needed any more, or null without one
     */
    protected fun conclude(written: String, draft: String?) {
        draft?.let { Drafts.delete(getApplication(), it) }
        removeUnused(written)
        isSent.value = true
    }

    override fun onCleared() {
        isGone = true
        waiting.clear()
        current?.cancel()
        uploader.shutdown()
    }

    protected fun api(): LemmyAPI? = client()?.create(LemmyAPI::class.java)

    private companion object {
        const val MANY = 100
    }
}
