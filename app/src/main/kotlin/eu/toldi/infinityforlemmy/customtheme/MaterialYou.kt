package eu.toldi.infinityforlemmy.customtheme

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.RequiresApi
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils

/** Themes in the colours that Android takes from the wallpaper. */
class MaterialYou(
    private val context: Context,
    private val settings: SharedPreferences,
    private val internalSettings: SharedPreferences,
    private val themes: Themes,
) {
    companion object {
        @JvmField
        val IS_AVAILABLE = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }

    /** Has to be called when the wallpaper may be another one than the last time. */
    fun update() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.getBoolean(SharedPreferencesUtils.ENABLE_MATERIAL_YOU, false)
                && internalSettings.getInt(SharedPreferencesUtils.MATERIAL_YOU_SENTRY_COLOR, 0) != getSample()) {
            apply()
        }
    }

    /** Makes the themes from the present colours and uses them. */
    @RequiresApi(Build.VERSION_CODES.S)
    fun apply() {
        internalSettings.edit().putInt(SharedPreferencesUtils.MATERIAL_YOU_SENTRY_COLOR, getSample()).apply()
        themes.saveAll(listOf(createLight(), createDark(), createAmoled()))
    }

    /** Tells whether the colours have changed. */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun getSample() = context.getColor(android.R.color.system_accent1_100)

    @RequiresApi(Build.VERSION_CODES.S)
    private fun createLight() = themes.predefined.getDefault(CustomThemeWrapper.LIGHT).apply {
        name = "Material You"
        val main = context.getColor(android.R.color.system_accent1_100)
        val onMain = context.getColor(android.R.color.system_neutral1_900)
        val card = context.getColor(android.R.color.system_neutral2_10)
        colorPrimary = main
        colorPrimaryDark = main
        colorPrimaryLightTheme = main
        colorAccent = context.getColor(android.R.color.system_accent3_300)
        backgroundColor = context.getColor(android.R.color.system_neutral1_50)
        cardViewBackgroundColor = card
        filledCardViewBackgroundColor = card
        commentBackgroundColor = card
        bottomAppBarBackgroundColor = main
        navBarColor = main
        primaryTextColor = onMain
        secondaryTextColor = context.getColor(android.R.color.system_neutral1_700)
        buttonTextColor = onMain
        bottomAppBarIconColor = onMain
        primaryIconColor = context.getColor(android.R.color.system_accent1_400)
        fabIconColor = onMain
        toolbarPrimaryTextAndIconColor = onMain
        toolbarSecondaryTextColor = onMain
        tabLayoutWithCollapsedCollapsingToolbarTabIndicator = onMain
        tabLayoutWithCollapsedCollapsingToolbarTextColor = onMain
        tabLayoutWithCollapsedCollapsingToolbarTabBackground = main
        tabLayoutWithExpandedCollapsingToolbarTabBackground = backgroundColor
        tabLayoutWithExpandedCollapsingToolbarTabIndicator = onMain
        tabLayoutWithExpandedCollapsingToolbarTextColor = onMain
        circularProgressBarBackground = context.getColor(android.R.color.system_accent1_10)
        dividerColor = context.getColor(android.R.color.system_neutral1_400)
        isLightStatusBar = true
        isChangeStatusBarIconColorAfterToolbarCollapsedInImmersiveInterface = false
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun createDark() = themes.predefined.getDefault(CustomThemeWrapper.DARK).apply {
        name = "Material You Dark"
        val main = context.getColor(android.R.color.system_accent2_800)
        val onMain = context.getColor(android.R.color.system_accent2_100)
        val icon = context.getColor(android.R.color.system_accent1_100)
        val card = context.getColor(android.R.color.system_neutral2_800)
        colorPrimary = main
        colorPrimaryDark = main
        colorPrimaryLightTheme = icon
        colorAccent = context.getColor(android.R.color.system_accent3_100)
        backgroundColor = context.getColor(android.R.color.system_neutral1_900)
        cardViewBackgroundColor = card
        filledCardViewBackgroundColor = card
        commentBackgroundColor = card
        bottomAppBarBackgroundColor = main
        navBarColor = main
        primaryTextColor = context.getColor(android.R.color.system_neutral1_10)
        secondaryTextColor = primaryTextColor
        buttonTextColor = context.getColor(android.R.color.system_neutral1_900)
        bottomAppBarIconColor = icon
        primaryIconColor = icon
        fabIconColor = context.getColor(android.R.color.system_neutral1_900)
        toolbarPrimaryTextAndIconColor = onMain
        toolbarSecondaryTextColor = onMain
        tabLayoutWithCollapsedCollapsingToolbarTabIndicator = onMain
        tabLayoutWithCollapsedCollapsingToolbarTextColor = onMain
        tabLayoutWithCollapsedCollapsingToolbarTabBackground = main
        tabLayoutWithExpandedCollapsingToolbarTabBackground = backgroundColor
        tabLayoutWithExpandedCollapsingToolbarTabIndicator = icon
        tabLayoutWithExpandedCollapsingToolbarTextColor = icon
        circularProgressBarBackground = context.getColor(android.R.color.system_accent1_900)
        dividerColor = context.getColor(android.R.color.system_neutral1_600)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun createAmoled() = themes.predefined.getDefault(CustomThemeWrapper.AMOLED).apply {
        name = "Material You Amoled"
        colorAccent = context.getColor(android.R.color.system_accent1_100)
        colorPrimaryLightTheme = context.getColor(android.R.color.system_accent1_100)
        fabIconColor = context.getColor(android.R.color.system_neutral1_900)
    }
}
