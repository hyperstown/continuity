package eu.toldi.infinityforlemmy.activities

import android.content.ClipboardManager
import android.content.SharedPreferences
import android.os.Bundle
import android.view.MenuItem
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.getSystemService
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.bottomsheetfragments.CreateThemeBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.ThemeMenuBottomSheetFragment
import eu.toldi.infinityforlemmy.customtheme.CustomTheme
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customtheme.ThemeItem
import eu.toldi.infinityforlemmy.customtheme.ThemeSaver
import eu.toldi.infinityforlemmy.customtheme.Themes
import eu.toldi.infinityforlemmy.customtheme.copy
import eu.toldi.infinityforlemmy.customviews.ColorDot
import eu.toldi.infinityforlemmy.databinding.ActivityThemesBinding
import eu.toldi.infinityforlemmy.databinding.ItemThemeBinding
import eu.toldi.infinityforlemmy.events.RecreateActivityEvent
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import javax.inject.Inject
import javax.inject.Named
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe

/** The user's own themes and those that come with the app. */
class ThemesActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var themes: Themes

    private lateinit var binding: ActivityThemesBinding
    private val saver by lazy { ThemeSaver(this, themes) }

    private companion object {
        const val POSITION_STATE = "position"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityThemesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, false)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()
        EventBus.getDefault().register(this)

        binding.create.setOnClickListener { CreateThemeBottomSheetFragment().show(supportFragmentManager, null) }
        var position = savedInstanceState?.getInt(POSITION_STATE)
        themes.own.observe(this) { own ->
            show(own)
            position?.let { binding.list.post { binding.list.scrollTo(0, it) } }
            position = null
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(POSITION_STATE, binding.list.scrollY)
    }

    private fun show(own: List<CustomTheme>) {
        binding.ownHeading.isVisible = own.isNotEmpty()
        binding.own.removeAllViews()
        own.forEach { shown -> add(shown, binding.own, isOwn = true, uses = ThemeItem.USES.map { it.field.get(shown) }) }

        binding.predefined.removeAllViews()
        themes.predefined.getAll(this).forEachIndexed { number, shown ->
            // The first ones apply as long as the user has not chosen anything else.
            add(shown, binding.predefined, isOwn = false,
                uses = ThemeItem.USES.mapIndexed { type, use -> type == number && own.none { use.field.get(it) } })
        }
    }

    /** @param uses for each type of [CustomThemeWrapper], whether the app uses the theme for it now */
    private fun add(shown: CustomTheme, list: LinearLayout, isOwn: Boolean, uses: List<Boolean>) {
        val row = ItemThemeBinding.inflate(layoutInflater, list, true)
        row.color.background = ColorDot.create(this, shown.colorPrimary, theme.secondaryTextColor)
        row.name.text = shown.name
        row.name.setTextColor(theme.primaryTextColor)
        row.uses.text = listOf(R.string.settings_customize_light_theme_title, R.string.settings_customize_dark_theme_title,
            R.string.settings_customize_amoled_theme_title).filterIndexed { type, _ -> uses[type] }.joinToString(" · ", transform = ::getString)
        row.uses.isVisible = uses.any { it }
        row.uses.setTextColor(theme.secondaryTextColor)
        row.copy.setColorFilter(theme.primaryIconColor)
        row.copy.setOnClickListener { startActivity(EditThemeActivity.create(this, shown)) }
        row.root.setOnClickListener { ThemeMenuBottomSheetFragment.show(this, shown, isOwn, uses) }
        typeface?.let {
            row.name.setTypeface(it)
            row.uses.setTypeface(it)
        }
    }

    // What the sheets offer

    /** @param type one of those of [CustomThemeWrapper] */
    fun use(chosen: CustomTheme, isOwn: Boolean, type: Int) {
        if (!isOwn && chosen.name == themes.predefined.getDefault(type, this).name) {
            themes.reset(type)
            return
        }
        val used = chosen.copy()
        if (!isOwn) {
            // What it is meant for is not what the user wants it for.
            ThemeItem.USES.forEach { it.field.set(used, false) }
        }
        ThemeItem.USES[type].field.set(used, true)
        saver.save(used, chosen.name.takeIf { isOwn })
    }

    fun rename(chosen: CustomTheme) = saver.askForName(chosen.name) { name ->
        saver.save(chosen.copy().also { it.name = name }, chosen.name)
    }

    fun askToDelete(chosen: CustomTheme) {
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.delete_theme)
            .setMessage(getString(R.string.delete_theme_dialog_message, chosen.name))
            .setPositiveButton(R.string.yes) { _, _ -> themes.delete(chosen.name) }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    /** Takes over a theme that somebody has shared, from the clipboard. */
    fun importTheme() {
        val text = getSystemService<ClipboardManager>()?.primaryClip?.getItemAt(0)?.coerceToText(this)
        if (text.isNullOrBlank()) {
            say(R.string.no_data_in_clipboard)
            return
        }
        val imported = themes.json.read(text.toString())
        if (imported == null) {
            say(R.string.parse_theme_failed)
            return
        }
        saver.save(imported, null) {
            Toast.makeText(applicationContext, R.string.import_theme_success, Toast.LENGTH_SHORT).show()
        }
    }

    private fun say(text: Int) = applySnackBarTheme(Snackbar.make(binding.root, text, Snackbar.LENGTH_SHORT)).show()

    @Subscribe
    fun onRecreateActivityEvent(event: RecreateActivityEvent) = ActivityCompat.recreate(this)

    override fun onDestroy() {
        EventBus.getDefault().unregister(this)
        super.onDestroy()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        applyFABTheme(binding.create, settings.getBoolean(SharedPreferencesUtils.USE_CIRCULAR_FAB, false))
        for (heading in listOf(binding.ownHeading, binding.predefinedHeading)) {
            heading.setTextColor(theme.secondaryTextColor)
            typeface?.let(heading::setTypeface)
            ViewCompat.setAccessibilityHeading(heading, true)
        }
    }
}
