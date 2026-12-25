package eu.toldi.infinityforlemmy.customtheme

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.events.RecreateActivityEvent
import org.greenrobot.eventbus.EventBus
import java.util.concurrent.Callable
import java.util.concurrent.Executor
import kotlin.reflect.KProperty1

/**
 * The themes that the user has made.
 *
 * @param settings where the colours of the themes are that the app uses, one for each type of [CustomThemeWrapper]. They are
 * empty as long as the app uses the one that comes with it.
 */
class Themes(
    private val database: RedditDataRoomDatabase,
    private val settings: List<SharedPreferences>,
    val predefined: PredefinedThemes,
    private val executor: Executor,
) {
    companion object {
        /** @return the settings for the constructor */
        @JvmStatic
        fun openSettings(context: Context): List<SharedPreferences> =
            listOf("light_theme", "dark_theme", "amoled_theme").map { context.getSharedPreferences("eu.toldi.infinityforlemmy.$it", 0) }

        // The settings have used these names since before the fields got theirs.
        private val keys = mapOf(
            "stickiedPostIconTint" to "stickiedPost",
            "noPreviewPostTypeBackgroundColor" to "noPreviewLinkBackgroundColor",
            "sendMessageIconColor" to "sentMessageIconColor",
            "isLightStatusBar" to "lightStatusBar",
            "isLightNavBar" to "lightNavBar",
            "isChangeStatusBarIconColorAfterToolbarCollapsedInImmersiveInterface" to "changeStatusBarIconColorImmersive",
        )

        fun getKey(field: KProperty1<CustomTheme, *>) = keys[field.name] ?: field.name
    }

    val json = ThemeJson { predefined.getDefault(it) }
    private val dao = database.customThemeDao()
    private val mainThread = Handler(Looper.getMainLooper())

    val own get() = dao.allCustomThemes

    /** The theme that is used for a type, or null as long as that is the one that comes with the app. */
    fun getUsed(type: Int) = when (type) {
        CustomThemeWrapper.DARK -> dao.darkCustomThemeLiveData
        CustomThemeWrapper.AMOLED -> dao.amoledCustomThemeLiveData
        else -> dao.lightCustomThemeLiveData
    }

    /**
     * Saves a theme, and uses it if it says so. If there is one with the same name that looks the same, they become one.
     *
     * @param replaced the name of the theme that this one takes the place of, if any
     * @param overwrites whether it may also take the place of one with its name that looks different
     * @param onDone gets whether the theme has been saved
     */
    fun save(theme: CustomTheme, replaced: String?, overwrites: Boolean, onDone: (Boolean) -> Unit) = executor.execute {
        val isSaved = database.runInTransaction(Callable {
            val saved = theme.copy()
            val namesake = dao.getCustomTheme(theme.name)?.takeIf { it.name != replaced }
            if (namesake != null && !overwrites) {
                if (!theme.looksLike(namesake)) {
                    return@Callable false
                }
                ThemeItem.USES.filter { it.field.get(namesake) }.forEach { it.copy(namesake, saved) }
            }
            listOfNotNull(replaced, namesake?.name).forEach(::remove)
            store(saved)
            true
        })
        mainThread.post {
            if (isSaved) {
                EventBus.getDefault().post(RecreateActivityEvent())
            }
            onDone(isSaved)
        }
    }

    /** Saves themes of the app's own making, in place of others with their names. */
    fun saveAll(themes: List<CustomTheme>) = change { themes.forEach(::replace) }

    /** Takes over the themes of a backup, in place of others with their names. Not for the main thread. */
    fun restore(themes: List<CustomTheme>) = database.runInTransaction(Runnable { themes.forEach(::replace) })

    fun delete(name: String) = change { remove(name) }

    /** Goes back to the theme that comes with the app. */
    fun reset(type: Int) = change {
        dao.stopUsing(type)
        settings[type].edit().clear().apply()
    }

    /** The app uses its own again. Not for the main thread. */
    fun deleteAll() {
        dao.deleteAll()
        settings.forEach { it.edit().clear().apply() }
    }

    private fun change(action: () -> Unit) = executor.execute {
        database.runInTransaction(Runnable(action))
        mainThread.post { EventBus.getDefault().post(RecreateActivityEvent()) }
    }

    /** The app goes back to its own theme where it has used this one. */
    private fun remove(name: String) {
        val theme = dao.getCustomTheme(name) ?: return
        dao.deleteCustomTheme(theme.name)
        ThemeItem.USES.forEachIndexed { type, use ->
            if (use.field.get(theme)) {
                settings[type].edit().clear().apply()
            }
        }
    }

    private fun replace(theme: CustomTheme) {
        remove(theme.name)
        store(theme)
    }

    private fun store(theme: CustomTheme) {
        ThemeItem.USES.forEachIndexed { type, use ->
            if (use.field.get(theme)) {
                dao.stopUsing(type)
                write(theme, settings[type])
            }
        }
        dao.insert(theme)
    }

    private fun write(theme: CustomTheme, settings: SharedPreferences) {
        val editor = settings.edit()
        ThemeItem.COLORS.forEach { editor.putInt(getKey(it.field), it.field.get(theme)) }
        ThemeItem.BARS.forEach { editor.putBoolean(getKey(it.field), it.field.get(theme)) }
        editor.apply()
    }
}
