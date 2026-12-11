package eu.toldi.infinityforlemmy.moderation

import eu.toldi.infinityforlemmy.R
import org.json.JSONObject

data class ContentRef(val kind: String, val id: Int, val permalink: String) {
    init { require(kind in setOf("post", "comment") && id > 0 && permalink.isNotBlank()) }
}

enum class ContentAction(val route: String, val setLabel: Int, val clearLabel: Int) {
    REMOVE("remove", R.string.mod_remove, R.string.mod_restore),
    LOCK("lock", R.string.mod_lock, R.string.mod_unlock),
    FEATURE("feature", R.string.mod_feature, R.string.mod_unfeature),
    BAN("ban_user", R.string.mod_ban, R.string.mod_unban)
}

data class ModeratorRoles(val user: Int, val admin: Boolean, val communities: Set<Int>) {
    fun moderates(community: Int) = admin || community in communities

    companion object {
        fun from(user: JSONObject): ModeratorRoles {
            val view = user.getJSONObject("local_user_view")
            val person = view.getJSONObject("person")
            val admin = view.getJSONObject("local_user").optBoolean("admin") || person.optBoolean("admin")
            val moderates = user.optJSONArray("moderates")
            val communities = if (moderates == null) emptySet() else (0 until moderates.length()).map {
                moderates.getJSONObject(it).getJSONObject("community").getInt("id")
            }.toSet()
            return ModeratorRoles(person.getInt("id"), admin, communities)
        }
    }
}

class ModeratedContent(private val ref: ContentRef, view: JSONObject, private val roles: ModeratorRoles) {
    private val item = view.getJSONObject(ref.kind)
    private val community = view.getJSONObject("community")
    private val author = view.getJSONObject("creator")
    private val banned = view.optBoolean("creator_banned_from_community")
    val title: String = if (ref.kind == "post") item.getString("name") else item.getString("content")
    val authorName: String = author.getString("name")
    val communityName: String = community.getString("name")

    init {
        require(item.getInt("id") == ref.id && item.getString("ap_id") == ref.permalink)
        require(roles.moderates(community.getInt("id")))
        item.getBoolean("removed")
        if (ref.kind == "post") {
            item.getBoolean("locked")
            item.getBoolean("featured_community")
        }
    }

    val actions = buildList {
        add(ContentAction.REMOVE)
        if (ref.kind == "post") addAll(listOf(ContentAction.LOCK, ContentAction.FEATURE))
        if (roles.user != author.getInt("id")) add(ContentAction.BAN)
    }

    fun enabled(action: ContentAction) = when (action) {
        ContentAction.REMOVE -> item.getBoolean("removed")
        ContentAction.LOCK -> item.getBoolean("locked")
        ContentAction.FEATURE -> item.getBoolean("featured_community")
        ContentAction.BAN -> banned
    }

    fun label(action: ContentAction) = if (enabled(action)) action.clearLabel else action.setLabel
    fun route(action: ContentAction) = if (action == ContentAction.BAN) "community" else ref.kind

    fun form(action: ContentAction, reason: String): Map<String, Any> {
        require(action in actions)
        val change = !enabled(action)
        return buildMap {
            if (action == ContentAction.BAN) {
                put("community_id", community.getInt("id"))
                put("person_id", author.getInt("id"))
                put("ban", change)
                put("remove_data", false)
            } else {
                put(ref.kind + "_id", ref.id)
                when (action) {
                    ContentAction.REMOVE -> put("removed", change)
                    ContentAction.LOCK -> put("locked", change)
                    ContentAction.FEATURE -> {
                        put("featured", change)
                        put("feature_type", "Community")
                    }
                    else -> error("Invalid content action")
                }
            }
            if ((action == ContentAction.REMOVE || action == ContentAction.BAN) && reason.isNotBlank()) {
                put("reason", reason.trim())
            }
        }
    }
}
