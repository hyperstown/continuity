package eu.toldi.infinityforlemmy.composer

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.MutableLiveData
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.LemmyAccountSettings
import eu.toldi.infinityforlemmy.account.LemmyLanguage
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.post.Crosspost
import eu.toldi.infinityforlemmy.post.ParsePost
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.PostActions
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher
import eu.toldi.infinityforlemmy.subreddit.ParseSubredditData
import eu.toldi.infinityforlemmy.subreddit.SubredditData
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call

/** What the author's instance knows about the community of a post, and the post on its way there. */
class PostComposerModel(application: Application) : ComposerModel(application) {
    lateinit var enricher: PostEnricher

    /** The community with its moderators and languages, or null while it is not known. */
    val community = MutableLiveData<SubredditData?>()

    /** Why it is not known. */
    val communityFailure = MutableLiveData<LoadFailure?>()

    /** The languages of the instance; those that the author reads come first. */
    val languages = MutableLiveData<List<LemmyLanguage>>(emptyList())

    /** The title of the linked page, until the screen has taken it. */
    val suggestedTitle = MutableLiveData<String?>()
    val isLookingForTitle = MutableLiveData(false)

    /** The posts that have the link already. */
    val crossposts = MutableLiveData<List<Crosspost>>(emptyList())
    private var link = ""
    private val handler = Handler(Looper.getMainLooper())

    /** The post as the instance has it, once it was sent. */
    var sent: Post? = null
        private set

    private var lookUp: Call<String>? = null
    /** Who asked for which community. */
    private var asked: Pair<String, String>? = null
    private var knownLanguages: String? = null
    private var onCommunityKnown: (() -> Unit)? = null

    /** Asks for a community by its full name, unless that is known already. */
    fun lookUp(name: String) {
        val account = author.value ?: return
        loadLanguages(account.accountName)
        val question = account.accountName to name
        if (asked == question && communityFailure.value == null) {
            return
        }
        asked = question
        onCommunityKnown = null
        lookUp?.cancel()
        community.value = null
        communityFailure.value = null
        if (name.isEmpty()) {
            return
        }
        val call = api()!!.communityInfo(name, account.accessToken)
        lookUp = call
        ApiCall.start(call, ParseSubredditData::readCommunity, object : ApiCall.Listener<SubredditData> {
            override fun onSuccess(result: SubredditData) {
                if (asked == question) {
                    community.value = result
                    onCommunityKnown?.invoke()
                    onCommunityKnown = null
                }
            }

            override fun onFailure(failure: LoadFailure) {
                if (asked == question) {
                    communityFailure.value = failure
                    if (onCommunityKnown != null) {
                        onCommunityKnown = null
                        isSending.value = false
                        tell(failure.describe(getApplication()))
                    }
                }
            }
        })
    }

    private fun loadLanguages(account: String) {
        if (knownLanguages == account) {
            return
        }
        knownLanguages = account
        languages.value = emptyList()
        ApiCall.start(api()!!.getSiteInfo(author.value!!.accessToken), { body ->
            val site = JSONObject(body)
            val own = site.optJSONObject("my_user")?.optJSONArray("discussion_languages") ?: JSONArray()
            // An account that never chose any reads all of them.
            val chosen = (0 until own.length()).map(own::getInt).takeIf { it.size < MANY }.orEmpty()
            LemmyAccountSettings.languages(site).sortedByDescending { it.id in chosen }
        }, object : ApiCall.Listener<List<LemmyLanguage>> {
            override fun onSuccess(result: List<LemmyLanguage>) {
                if (knownLanguages == account) {
                    languages.value = result
                }
            }

            override fun onFailure(failure: LoadFailure) {
                // The next look at the community asks again.
                knownLanguages = null
            }
        })
    }

    /** Asks the instance for the title of a page. */
    fun suggestTitle(address: String) {
        val api = api() ?: return
        if (isLookingForTitle.value == true) {
            return
        }
        isLookingForTitle.value = true
        ApiCall.start(api.getSiteMetadata(address), { body ->
            JSONObject(body).getJSONObject("metadata").optString("title").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        }, object : ApiCall.Listener<String> {
            override fun onSuccess(result: String) {
                isLookingForTitle.value = false
                if (result.isEmpty()) message.value = getApplication<Application>().getString(R.string.suggest_title_failed)
                else suggestedTitle.value = result.trim().replace(Regex("\\s+"), " ").take(PostForm.MAX_TITLE)
            }

            override fun onFailure(failure: LoadFailure) {
                isLookingForTitle.value = false
                message.value = getApplication<Application>().getString(R.string.suggest_title_failed)
            }
        })
    }

    /** Has to be called with every change of the link. Looks for it once the author has stopped typing. */
    fun findCrossposts(address: String) {
        if (address == link) {
            return
        }
        link = address
        crossposts.value = emptyList()
        handler.removeCallbacksAndMessages(null)
        if (address.isNotEmpty()) {
            handler.postDelayed({ search(address) }, PAUSE)
        }
    }

    private fun search(address: String) {
        val account = author.value
        // The posts of another instance would not open: they have other numbers there.
        if (account == null || account.instance_url.trimEnd('/') != clients.baseURL) {
            return
        }
        val query = mapOf<String, Any>("q" to address, "type_" to "Url", "listing_type" to "All", "sort" to "New", "limit" to 10,
            "auth" to account.accessToken)
        ApiCall.start(api()!!.search(query), { Crosspost.readAll(JSONObject(it).getJSONArray("posts")) },
            object : ApiCall.Listener<List<Crosspost>> {
                override fun onSuccess(result: List<Crosspost>) {
                    if (address == link) {
                        crossposts.value = result
                    }
                }

                // It is only a hint.
                override fun onFailure(failure: LoadFailure) = Unit
            })
    }

    override fun onCleared() {
        super.onCleared()
        handler.removeCallbacksAndMessages(null)
    }

    /** @param draft the key of the draft that is not needed any more once the post is there, or null without one */
    fun send(form: PostForm, draft: String?) {
        val account = author.value ?: return
        val id = community.value?.id
        if (form.isNew && id == null) {
            isSending.value = true
            lookUp(form.community)
            onCommunityKnown = {
                isSending.value = false
                send(form, draft)
            }
            return
        }
        val request = form.toRequest(id ?: 0) + ("auth" to account.accessToken)
        val api = api()!!
        send(if (form.isNew) api.postCreate(request) else api.postUpdate(request), { body ->
            ParsePost.readAnswer(body).also { enricher.enrich(listOf(it)) }
        }) { post ->
            if (!form.isNew) {
                PostActions.renew(post)
            }
            sent = post
            conclude(form.link + "\n" + form.thumbnail + "\n" + form.text, draft)
        }
    }

    private companion object {
        const val MANY = 100
        /** How long the author does not type before the app looks for the link, in milliseconds. */
        const val PAUSE = 500L
    }
}
