package eu.toldi.infinityforlemmy.account

import androidx.lifecycle.MutableLiveData
import eu.toldi.infinityforlemmy.utils.LemmyFormModel
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit

/** What the user has uploaded, as far as it has been loaded, and what of it they have selected. */
class UploadedMediaModel : LemmyFormModel() {
    /** What became of deleting several files. */
    data class Deletion(val deleted: Int, val failed: Int, val problem: Message?)

    /** The newest come first. */
    val items = MutableLiveData<List<UploadedImage>>(emptyList())
    /** The names of the selected files, or null while the user is not selecting. */
    val selected = MutableLiveData<Set<String>?>(null)
    /** To be told to the user, and then to be set to null. */
    val deletion = MutableLiveData<Deletion?>()
    /** Whether everything has been loaded. */
    var isComplete = false
        private set
    /** Whether the instance is older than Lemmy 0.19.4 and has no list. */
    var isUnsupported = false
        private set
    /** Whether what is loaded from now on is selected, too. */
    private var isSelectingAll = false
    private var pages = 0
    private var request: Call<String>? = null
    private lateinit var api: UploadedMediaAPI

    fun start(client: Retrofit) {
        if (!::api.isInitialized) {
            api = client.create(UploadedMediaAPI::class.java)
            state.value = State.READY
            loadMore()
        }
    }

    fun refresh() {
        if (state.value == State.READY || state.value == State.ERROR) {
            load(1)
        }
    }

    fun loadMore() {
        if (!isComplete && (state.value == State.READY || state.value == State.ERROR)) {
            load(pages + 1)
        }
    }

    private fun load(page: Int) {
        state.value = State.LOADING
        request = api.list(page, UploadedImage.LIMIT)
        request!!.enqueue(object : Callback<String> {
            override fun onResponse(call: Call<String>, response: Response<String>) {
                val rows = response.body()?.let { runCatching { UploadedImage.parse(JSONObject(it)) }.getOrNull() }
                response.errorBody()?.close()
                isUnsupported = response.code() == 404
                if (isUnsupported) {
                    isComplete = true
                    state.value = State.READY
                } else if (rows == null) {
                    fail()
                } else {
                    show(page, rows)
                }
            }

            override fun onFailure(call: Call<String>, t: Throwable) {
                if (!call.isCanceled) {
                    fail()
                }
            }
        })
    }

    private fun fail() {
        isSelectingAll = false
        state.value = State.ERROR
    }

    private fun show(page: Int, rows: List<UploadedImage>) {
        pages = page
        isComplete = rows.size < UploadedImage.LIMIT
        val known = if (page == 1) emptyList() else items.value!!
        // Something that was uploaded in the meantime moves the others to the next page.
        items.value = (known + rows).distinctBy { it.alias }
        if (page == 1) {
            selected.value = selected.value?.intersect(rows.map { it.alias }.toSet())
        }
        state.value = State.READY
        if (isSelectingAll) {
            selectAll()
        }
    }

    // Selecting

    fun startSelecting() {
        selected.value = emptySet()
    }

    /** Selects the file, or no longer if it was selected. */
    fun toggle(item: UploadedImage) {
        isSelectingAll = false
        val aliases = selected.value.orEmpty()
        selected.value = if (item.alias in aliases) aliases - item.alias else aliases + item.alias
    }

    /** Also loads what is not there yet. */
    fun selectAll() {
        selected.value = items.value!!.map { it.alias }.toSet()
        isSelectingAll = !isComplete
        loadMore()
    }

    fun stopSelecting() {
        isSelectingAll = false
        selected.value = null
    }

    fun getSelected() = items.value!!.filter { it.alias in selected.value.orEmpty() }

    /** Goes on when the user leaves the screen. */
    fun delete(files: List<UploadedImage>) {
        if (state.value != State.BUSY) {
            stopSelecting()
            // It could bring back what is deleted now.
            request?.cancel()
            state.value = State.BUSY
            delete(files, Deletion(0, 0, null))
        }
    }

    private fun delete(files: List<UploadedImage>, soFar: Deletion) {
        val file = files.firstOrNull()
        if (file == null) {
            // What comes next has moved forward on the instance.
            pages = items.value!!.size / UploadedImage.LIMIT
            deletion.value = soFar
            state.value = State.READY
            if (soFar.failed > 0) {
                // Lemmy can have forgotten a file that is still there.
                refresh()
            }
            return
        }
        fun goOn(problem: Message?) = delete(files.drop(1),
            if (problem == null) soFar.copy(deleted = soFar.deleted + 1) else soFar.copy(failed = soFar.failed + 1, problem = problem))
        // The answer has no content.
        api.delete(file.deleteToken, file.alias).enqueue(object : Callback<String> {
            override fun onResponse(call: Call<String>, response: Response<String>) {
                val error = response.errorBody()?.use { it.string() }
                if (response.isSuccessful) {
                    items.value = items.value!! - file
                    goOn(null)
                } else {
                    goOn(Message(detail = errorCode(error), status = response.code()))
                }
            }

            override fun onFailure(call: Call<String>, t: Throwable) = goOn(Message(detail = t.localizedMessage))
        })
    }
}
