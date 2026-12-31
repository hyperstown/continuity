package eu.toldi.infinityforlemmy.user

import android.content.SharedPreferences
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData
import eu.toldi.infinityforlemmy.utils.APIUtils
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils

/** What a community or a person goes by. */
enum class NameStyle(internal val value: String) {
    DISPLAY_NAME("display_name"),
    NAME("name"),
    /** As in the addresses of the website. */
    PREFIXED_NAME("prefixed_name"),
}

/** After which names there is an instance. */
enum class NamedInstances(internal val value: String, @StringRes val title: Int) {
    ALL("all", R.string.names_instances_all),
    OTHERS("others", R.string.names_instances_others),
    NONE("none", R.string.names_instances_none),
}

/** What has a name. */
enum class NameKind(private val key: String, private val prefix: String, @StringRes private val plainName: Int, @StringRes private val prefixedName: Int) {
    COMMUNITY("community", "c/", R.string.names_community_name, R.string.names_community_prefixed),
    PERSON("user", "u/", R.string.names_user_name, R.string.names_user_prefixed);

    private val styleKey get() = key + "_name_style"
    private val instancesKey get() = key + "_name_instances"

    @StringRes
    fun getTitle(style: NameStyle) = when (style) {
        NameStyle.DISPLAY_NAME -> R.string.names_display_name
        NameStyle.NAME -> plainName
        NameStyle.PREFIXED_NAME -> prefixedName
    }

    fun choose(settings: SharedPreferences, style: NameStyle) = settings.edit().putString(styleKey, style.value).apply()

    fun choose(settings: SharedPreferences, instances: NamedInstances) = settings.edit().putString(instancesKey, instances.value).apply()

    internal fun getStyle(settings: SharedPreferences) = settings.getString(styleKey, null).let { value -> NameStyle.values().find { it.value == value } }

    internal fun getInstances(settings: SharedPreferences) =
        settings.getString(instancesKey, null).let { value -> NamedInstances.values().find { it.value == value } }

    internal fun write(name: String, displayName: String?, style: NameStyle) = when (style) {
        NameStyle.DISPLAY_NAME -> if (displayName.isNullOrBlank()) name else displayName
        NameStyle.NAME -> name
        NameStyle.PREFIXED_NAME -> prefix + name
    }
}

/** Where names are. Each place had two switches of its own, which count until the user has chosen something for all of them. */
enum class NamePlace(internal val hidingKey: String, internal val displayNameKey: String) {
    LIST(SharedPreferencesUtils.HIDE_SUBREDDIT_AND_USER_PREFIX, SharedPreferencesUtils.POST_DISPLAY_NAME_INSTEAD_OF_USERNAME),
    /** Its switches are in the file for the screen of a post. */
    POST(SharedPreferencesUtils.HIDE_SUBREDDIT_AND_USER_PREFIX, SharedPreferencesUtils.POST_DETAIL_DISPLAY_NAME_INSTEAD_OF_USERNAME),
    COMMENT(SharedPreferencesUtils.COMMENT_HIDE_USER_INSTANCE, SharedPreferencesUtils.COMMENT_DISPLAY_NAME_INSTEAD_OF_USERNAME),
}

data class NameFormat(val style: NameStyle, val instances: NamedInstances)

/** How the user wants names to be written, as it was at one moment. */
data class NameSettings(
    val communities: NameFormat,
    val people: NameFormat,
    /** Whether an instance has the color of the name before it, and not a paler one. */
    val colorsInstances: Boolean,
    val marksNewAccounts: Boolean,
    /** The instance that the user reads, such as lemmy.world. */
    val ownInstance: String,
) {
    /** @property instance null if it is not to be shown */
    data class Written(val name: String, val instance: String?)

    fun getFormat(kind: NameKind) = when (kind) {
        NameKind.COMMUNITY -> communities
        NameKind.PERSON -> people
    }

    fun write(kind: NameKind, displayName: String?, fullName: String): Written {
        val (name, instance) = LemmyUtils.splitFullName(fullName)
        val format = getFormat(kind)
        val isShown = instance.isNotEmpty() && when (format.instances) {
            NamedInstances.ALL -> true
            NamedInstances.OTHERS -> !instance.equals(ownInstance, ignoreCase = true)
            NamedInstances.NONE -> false
        }
        return Written(kind.write(name, displayName, format.style), instance.takeIf { isShown })
    }

    /** The communities with what they go by where there is no room for more, and in that order. */
    fun list(communities: List<SubscribedSubredditData>): List<Pair<String, SubscribedSubredditData>> =
        communities.map { write(NameKind.COMMUNITY, it.name, it.qualified_name).name to it }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.first })

    companion object {
        const val COLORS_INSTANCES = "instance_in_name_color"

        /**
         * @param account the full name of the user's account, or null
         * @param switches where the switches are that the place once had
         */
        @JvmStatic
        @JvmOverloads
        fun read(settings: SharedPreferences, account: String?, place: NamePlace, switches: SharedPreferences = settings): NameSettings {
            val style = if (switches.getBoolean(place.displayNameKey, true)) NameStyle.DISPLAY_NAME else NameStyle.NAME
            val instances = if (switches.getBoolean(place.hidingKey, false)) NamedInstances.NONE else NamedInstances.ALL
            fun read(kind: NameKind) = NameFormat(kind.getStyle(settings) ?: style, kind.getInstances(settings) ?: instances)
            return NameSettings(
                communities = read(NameKind.COMMUNITY),
                people = read(NameKind.PERSON),
                colorsInstances = settings.getBoolean(COLORS_INSTANCES, false),
                marksNewAccounts = settings.getBoolean(SharedPreferencesUtils.MARK_NEW_ACCOUNTS, true),
                ownInstance = if (account != null) LemmyUtils.splitFullName(account)[1]
                    else LemmyUtils.host(settings.getString(SharedPreferencesUtils.ANONYMOUS_ACCOUNT_INSTANCE, APIUtils.API_BASE_URI)!!),
            )
        }
    }
}
