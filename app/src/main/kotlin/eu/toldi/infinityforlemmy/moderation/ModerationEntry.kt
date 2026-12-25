package eu.toldi.infinityforlemmy.moderation

import eu.toldi.infinityforlemmy.utils.JSONUtils
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import org.json.JSONObject

private fun JSONObject.text(key: String) = JSONUtils.text(this, key)

private fun JSONObject.time(key: String) = LemmyUtils.dateStringToMills(text(key))

/** Of a person or a community. */
private fun JSONObject.fullName() = LemmyUtils.fullName(getString("name"), getString("actor_id"))

/** Something in one of the lists for moderators. What the user decides shows in the list until it is loaded again. */
sealed class ModerationEntry {
    /** Tells the entries of a list apart. */
    abstract val id: Int
}

/**
 * Somebody's report of a post, a comment or a private message.
 *
 * @property kind "post", "comment" or "private_message", as in the paths of Lemmy's API
 * @property text what the report is about, as it was at that time: the title of the post, or all of the comment or the message
 * @property author who wrote that
 * @property community its full name, or "" for a private message
 * @property postId 0 for a private message
 * @property commentId 0 if it is not about a comment
 * @property resolver who said that nothing more is to be done, or "" if nobody did or the instance does not tell
 */
class Report(
    val kind: String,
    override val id: Int,
    val text: String,
    val author: String,
    val community: String,
    val reason: String,
    val reporter: String,
    val time: Long,
    val postId: Int,
    val commentId: Int,
    var isResolved: Boolean,
    var resolver: String,
) : ModerationEntry() {
    /** Takes over whether it is resolved from the answer to a change of that. */
    fun takeAnswer(body: String) {
        val answer = read(kind, JSONObject(body).getJSONObject(kind + "_report_view"))
        isResolved = answer.isResolved
        resolver = answer.resolver
    }

    companion object {
        /** Where the reports of each kind keep what they are about. */
        private val TEXTS = mapOf("post" to "original_post_name", "comment" to "original_comment_text", "private_message" to "original_pm_text")

        @JvmStatic
        fun read(kind: String, view: JSONObject): Report {
            val report = view.getJSONObject(kind + "_report")
            return Report(
                kind = kind,
                id = report.getInt("id"),
                text = report.text(TEXTS.getValue(kind)),
                author = view.optJSONObject(kind + "_creator")?.fullName().orEmpty(),
                community = view.optJSONObject("community")?.fullName().orEmpty(),
                reason = report.text("reason"),
                reporter = view.getJSONObject("creator").fullName(),
                time = report.time("published"),
                postId = view.optJSONObject("post")?.getInt("id") ?: 0,
                commentId = view.optJSONObject("comment")?.getInt("id") ?: 0,
                isResolved = report.getBoolean("resolved"),
                resolver = view.optJSONObject("resolver")?.fullName().orEmpty(),
            )
        }
    }
}

/**
 * Somebody who wants to join the instance.
 *
 * @property answer to what the instance asks everybody who wants to join
 * @property admin who has decided, or ""
 * @property denial why it was denied, or ""
 */
class Application(
    override val id: Int,
    val applicant: String,
    val answer: String,
    val email: String,
    val time: Long,
    var isAccepted: Boolean,
    var admin: String,
    var denial: String,
) : ModerationEntry() {
    val isDecided get() = admin.isNotEmpty()

    /** Writes the form for a decision on it. */
    fun write(isAccepted: Boolean, decision: Decision): Map<String, Any> = buildMap {
        put("id", id)
        put("approve", isAccepted)
        if (!isAccepted && decision.reason.isNotEmpty()) {
            put("deny_reason", decision.reason)
        }
    }

    /** Takes over what was decided from the answer of the instance. */
    fun takeAnswer(body: String) {
        val answer = read(JSONObject(body).getJSONObject("registration_application"))
        isAccepted = answer.isAccepted
        admin = answer.admin
        denial = answer.denial
    }

    companion object {
        @JvmStatic
        fun read(view: JSONObject): Application {
            val application = view.getJSONObject("registration_application")
            val user = view.getJSONObject("creator_local_user")
            return Application(
                id = application.getInt("id"),
                applicant = view.getJSONObject("creator").fullName(),
                answer = application.text("answer"),
                email = user.text("email"),
                time = application.time("published"),
                isAccepted = user.optBoolean("accepted_application"),
                admin = view.optJSONObject("admin")?.fullName().orEmpty(),
                denial = application.text("deny_reason"),
            )
        }
    }
}

/**
 * Somebody who is banned from the instance.
 *
 * @property end when the ban ends, or 0 if it does not
 */
class BannedPerson(override val id: Int, val name: String, val end: Long, var isBanned: Boolean) : ModerationEntry() {
    companion object {
        @JvmStatic
        fun read(view: JSONObject): BannedPerson {
            val person = view.getJSONObject("person")
            return BannedPerson(person.getInt("id"), person.fullName(), person.time("ban_expires"), true)
        }

        @JvmStatic
        fun readAll(body: String): List<BannedPerson> {
            val list = JSONObject(body).getJSONArray("banned")
            return List(list.length()) { read(list.getJSONObject(it)) }
        }
    }
}

/** @property voter the full name */
class Vote(override val id: Int, val voter: String, val isUp: Boolean) : ModerationEntry() {
    companion object {
        @JvmStatic
        fun read(view: JSONObject): Vote {
            val voter = view.getJSONObject("creator")
            return Vote(voter.getInt("id"), voter.fullName(), view.getInt("score") > 0)
        }
    }
}

/**
 * Something that a moderator or an administrator has done.
 *
 * @property id only differs between entries for the same [action]
 * @property isUndoing whether they have undone it
 * @property text the title of the post or the whole comment, if it is about one of these
 * @property person whom it is about, or who wrote the comment, or ""
 * @property community where it was, or what it is about, or ""
 * @property moderator "" if the instance does not tell
 * @property end when the ban ends, or 0
 */
class LogEntry(
    val action: LogAction,
    override val id: Int,
    val isUndoing: Boolean,
    val text: String,
    val person: String,
    val community: String,
    val reason: String,
    val moderator: String,
    val time: Long,
    val end: Long,
    val postId: Int,
    val commentId: Int,
) : ModerationEntry() {
    companion object {
        private fun read(action: LogAction, view: JSONObject): LogEntry {
            val entry = view.getJSONObject(action.entry)
            val post = view.optJSONObject("post")
            val comment = view.optJSONObject("comment")
            fun name(vararg keys: String) = keys.firstNotNullOfOrNull(view::optJSONObject)?.fullName().orEmpty()
            return LogEntry(
                action = action,
                id = entry.getInt("id"),
                isUndoing = action.isUndoing(entry),
                text = comment?.text("content") ?: post?.text("name").orEmpty(),
                person = name("banned_person", "modded_person", "commenter"),
                community = name("community"),
                reason = entry.text("reason"),
                moderator = name("moderator", "admin"),
                time = entry.time("when_"),
                end = entry.time("expires"),
                postId = post?.getInt("id") ?: 0,
                commentId = comment?.getInt("id") ?: 0,
            )
        }

        /** Reads the lists of an answer, each from the newest entry to the oldest. */
        fun readLists(body: String): List<List<LogEntry>> {
            val answer = JSONObject(body)
            return LogAction.values().map { action ->
                val list = answer.optJSONArray(action.list)
                List(list?.length() ?: 0) { read(action, list!!.getJSONObject(it)) }
            }
        }
    }
}
