package eu.toldi.infinityforlemmy.moderation

import eu.toldi.infinityforlemmy.R
import org.json.JSONObject

data class ContentRef(val kind: String, val id: Int, val permalink: String) {
    init { require(kind in setOf("post", "comment") && id > 0 && permalink.isNotBlank()) }
}

enum class ContentAction(val route: String, val setLabel: Int, val clearLabel: Int, val takesReason: Boolean = false) {
    REMOVE("remove", R.string.mod_remove, R.string.mod_restore, true),
    LOCK("lock", R.string.mod_lock, R.string.mod_unlock),
    FEATURE("feature", R.string.mod_feature, R.string.mod_unfeature),
    FEATURE_LOCAL("feature", R.string.admin_feature_local, R.string.admin_unfeature_local),
    DISTINGUISH("distinguish", R.string.mod_distinguish, R.string.mod_undistinguish),
    BAN("ban_user", R.string.mod_ban, R.string.mod_unban, true),
    BAN_SITE("ban", R.string.admin_ban, R.string.admin_unban, true),
    PURGE("purge", R.string.admin_purge, R.string.admin_purge, true)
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

    private val ownContent = roles.user == author.getInt("id")
    val kind: String get() = ref.kind

    val actions = buildList {
        add(ContentAction.REMOVE)
        if (ref.kind == "post") addAll(listOf(ContentAction.LOCK, ContentAction.FEATURE))
        if (ref.kind == "post" && roles.admin) add(ContentAction.FEATURE_LOCAL)
        // Lemmy only lets moderators distinguish their own comments.
        if (ref.kind == "comment" && ownContent) add(ContentAction.DISTINGUISH)
        if (!ownContent) add(ContentAction.BAN)
        if (!ownContent && roles.admin) add(ContentAction.BAN_SITE)
        if (roles.admin) add(ContentAction.PURGE)
    }

    fun enabled(action: ContentAction) = when (action) {
        ContentAction.REMOVE -> item.getBoolean("removed")
        ContentAction.LOCK -> item.getBoolean("locked")
        ContentAction.FEATURE -> item.getBoolean("featured_community")
        ContentAction.FEATURE_LOCAL -> item.optBoolean("featured_local")
        ContentAction.DISTINGUISH -> item.optBoolean("distinguished")
        ContentAction.BAN -> banned
        ContentAction.BAN_SITE -> author.optBoolean("banned")
        ContentAction.PURGE -> false
    }

    fun label(action: ContentAction) = if (enabled(action)) action.clearLabel else action.setLabel
    fun route(action: ContentAction) = when (action) {
        ContentAction.BAN -> "community"
        ContentAction.BAN_SITE -> "user"
        else -> ref.kind
    }

    fun form(action: ContentAction, reason: String): Map<String, Any> {
        require(action in actions)
        val change = !enabled(action)
        return buildMap {
            when (action) {
                ContentAction.BAN -> {
                    put("community_id", community.getInt("id"))
                    put("person_id", author.getInt("id"))
                    put("ban", change)
                    put("remove_data", false)
                }
                ContentAction.BAN_SITE -> {
                    put("person_id", author.getInt("id"))
                    put("ban", change)
                    put("remove_data", false)
                }
                else -> {
                    put(ref.kind + "_id", ref.id)
                    when (action) {
                        ContentAction.REMOVE -> put("removed", change)
                        ContentAction.LOCK -> put("locked", change)
                        ContentAction.FEATURE, ContentAction.FEATURE_LOCAL -> {
                            put("featured", change)
                            put("feature_type", if (action == ContentAction.FEATURE) "Community" else "Local")
                        }
                        ContentAction.DISTINGUISH -> put("distinguished", change)
                        ContentAction.PURGE -> Unit
                        else -> error("Invalid content action")
                    }
                }
            }
            if (action.takesReason && reason.isNotBlank()) {
                put("reason", reason.trim())
            }
        }
    }
}
