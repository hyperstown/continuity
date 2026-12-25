package eu.toldi.infinityforlemmy.media

import android.app.Application
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.events.PostChangedEvent
import eu.toldi.infinityforlemmy.post.Post
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import retrofit2.Call
import javax.inject.Inject

/** What the viewer shows. It begins with the extras of the viewer's intent, which have the names below. */
class MediaModel(application: Application, private val state: SavedStateHandle) : AndroidViewModel(application) {
    companion object {
        /** An [ArrayList] of [Media]. */
        const val MEDIA = "media"
        /** A [MediaLink.Page] that has to be looked up. */
        const val WEB_PAGE = "web_page"
        /** The [Post] that has the media. */
        const val POST = "post"
        const val TITLE = "title"
        /** Which of the media to start with, counted from 0. */
        const val PAGE = "page"
        /** Where to start in a video, in milliseconds. */
        const val POSITION = "position"
        const val IS_NSFW = "is_nsfw"

        fun of(activity: FragmentActivity): MediaModel = ViewModelProvider(activity)[MediaModel::class.java]
    }

    @Inject
    lateinit var lookup: MediaLookup

    /** Null as long as only a page of a website is known. */
    val media: LiveData<ArrayList<Media>?> = state.getLiveData(MEDIA)
    /** Why the page could not be looked up. */
    val failure = MutableLiveData<LoadFailure?>()
    val post: LiveData<Post?> = state.getLiveData(POST)
    val title: LiveData<String?> = state.getLiveData(TITLE)
    /** Which of the media is in front. */
    val page: MutableLiveData<Int> = state.getLiveData(PAGE, 0)
    val areBarsShown = MutableLiveData<Boolean>()
    /** The video in front, or null if that is something else. */
    val video = MutableLiveData<VideoModel?>()

    val isNsfw get() = state.get<Boolean>(IS_NSFW) ?: false
    /** Where the media come from. */
    private val webPage: MediaLink.Page? = state[WEB_PAGE] ?: post.value?.videoPage
    private var request: Call<String>? = null

    init {
        (application as Infinity).appComponent.inject(this)
        EventBus.getDefault().register(this)
        if (media.value == null) {
            val found = post.value?.let(Media::of).orEmpty()
            if (found.isNotEmpty()) state[MEDIA] = ArrayList(found) else lookUp()
        }
    }

    fun lookUp() {
        val webPage = webPage ?: return
        failure.value = null
        request?.cancel()
        request = lookup.start(webPage, object : ApiCall.Listener<MediaLookup.Found> {
            override fun onSuccess(found: MediaLookup.Found) {
                request = null
                val post = post.value
                if (post != null) {
                    // Its files are named after the post.
                    post.videoUrl = found.media[0].address
                    state[MEDIA] = ArrayList(Media.of(post))
                } else {
                    if (found.title.isNotEmpty()) {
                        state[TITLE] = found.title
                    }
                    state[MEDIA] = ArrayList(found.media)
                }
            }

            override fun onFailure(reason: LoadFailure) {
                request = null
                failure.value = reason
            }
        })
    }

    /** @return false if the address of the file is the only one there is */
    fun lookUpAgain(): Boolean {
        // Websites change the addresses of their files.
        if (webPage != null && request == null) {
            lookUp()
        }
        return webPage != null
    }

    /** Where the video on this page should start, but only the first time. */
    fun takePosition(page: Int): Long {
        val position = state.get<Long>(POSITION) ?: 0
        if (position == 0L || page != this.page.value) {
            return 0
        }
        state[POSITION] = 0L
        return position
    }

    @Subscribe
    fun onPostChanged(event: PostChangedEvent) {
        val shown = post.value
        if (shown != null && shown.id == event.post.id) {
            state[POST] = event.post
        }
    }

    override fun onCleared() {
        request?.cancel()
        EventBus.getDefault().unregister(this)
    }
}
