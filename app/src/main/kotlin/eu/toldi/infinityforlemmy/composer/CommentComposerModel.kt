package eu.toldi.infinityforlemmy.composer

import android.app.Application
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.LoadFailure
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.comment.CommentActions
import eu.toldi.infinityforlemmy.events.CommentSentEvent
import org.greenrobot.eventbus.EventBus
import org.json.JSONObject

/** A comment on its way to the instance: a new one, or a change of one. */
class CommentComposerModel(application: Application) : ComposerModel(application) {
    /**
     * A post or comment to answer, as the instance knows it that the app shows.
     *
     * @property comment the number of the comment, or 0 to answer the post itself
     * @property permalink its address, where other instances find it
     * @property origin the address of the instance
     * @property reader the full name of the account that the app shows it to, or null if signed out
     * @property readerToken what that account is signed in with
     */
    class Target(val post: Int, val comment: Int, val permalink: String, val origin: String, val reader: String?, val readerToken: String?)

    /** @param language the number that the author's instance has for it, or null to let that choose */
    fun answer(target: Target, text: String, language: Int?, draft: String?) {
        val account = author.value ?: return
        if (account.instance_url.trimEnd('/') == target.origin) {
            create(target, target.post, target.comment, text, language, draft)
            return
        }
        // The author's instance has its own numbers, and may have to fetch this first.
        send(api()!!.resolveObject(target.permalink, account.accessToken), { body ->
            val kind = if (target.comment == 0) "post" else "comment"
            val found = JSONObject(body).getJSONObject(kind).getJSONObject(kind)
            if (target.comment == 0) found.getInt("id") to 0 else found.getInt("post_id") to found.getInt("id")
        }, R.string.comment_target_unavailable) { (post, comment) -> create(target, post, comment, text, language, draft) }
    }

    private fun create(target: Target, post: Int, parent: Int, text: String, language: Int?, draft: String?) {
        val account = author.value!!
        val request = mutableMapOf<String, Any>("content" to text, "post_id" to post, "auth" to account.accessToken)
        if (parent != 0) {
            request["parent_id"] = parent
        }
        language?.let { request["language_id"] = it }
        send(api()!!.postComment(request), Comment::readAnswer) { comment ->
            if (account.accountName == target.reader && account.instance_url.trimEnd('/') == target.origin) {
                EventBus.getDefault().post(CommentSentEvent(comment))
            } else {
                showToReader(comment, target)
            }
            conclude(text, draft)
        }
    }

    /** Looks the comment up as the account that the app shows: another instance needs to be told of it. */
    private fun showToReader(comment: Comment, target: Target) {
        val call = clients.forAccount(target.origin, target.readerToken).create(LemmyAPI::class.java)
            .resolveObject(comment.link, target.readerToken)
        ApiCall.start(call, { body -> Comment.read(JSONObject(body).getJSONObject("comment")) },
            object : ApiCall.Listener<Comment> {
                override fun onSuccess(result: Comment) = EventBus.getDefault().post(CommentSentEvent(result))

                // It was sent, and will show up later.
                override fun onFailure(failure: LoadFailure) = Unit
            })
    }

    /** @param language see [answer], or null to leave it as it is */
    fun change(comment: Int, text: String, language: Int?, draft: String?) {
        val token = author.value?.accessToken ?: return
        val request = mutableMapOf<String, Any>("comment_id" to comment, "content" to text, "auth" to token)
        language?.let { request["language_id"] = it }
        send(api()!!.commentEdit(request), Comment::readAnswer) { changed ->
            CommentActions.renew(changed)
            conclude(text, draft)
        }
    }
}
