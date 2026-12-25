package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.StringRes
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomTheme
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customtheme.ThemeItem
import eu.toldi.infinityforlemmy.customtheme.ThemeSaver
import eu.toldi.infinityforlemmy.customtheme.Themes
import eu.toldi.infinityforlemmy.customtheme.copy
import eu.toldi.infinityforlemmy.customtheme.looksLike
import eu.toldi.infinityforlemmy.customviews.ColorDot
import eu.toldi.infinityforlemmy.customviews.ColorPickerDialog
import eu.toldi.infinityforlemmy.databinding.ActivityEditThemeBinding
import eu.toldi.infinityforlemmy.databinding.ItemThemeValueBinding
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named

/** Changes one of the user's themes, or makes a new one out of another. */
class EditThemeActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var themes: Themes

    private lateinit var binding: ActivityEditThemeBinding
    private lateinit var original: CustomTheme
    /** The theme with what the user has changed here. */
    private lateinit var edited: CustomTheme
    private val isNew get() = intent.getBooleanExtra(IS_NEW, false)
    private val saver by lazy { ThemeSaver(this, themes) }

    companion object {
        private const val THEME = "theme"
        private const val IS_NEW = "is_new"

        /** @param theme one of the user's own */
        @JvmStatic
        fun edit(context: Context, theme: CustomTheme): Intent = Intent(context, EditThemeActivity::class.java).putExtra(THEME, theme)

        /** @param model what the new theme is like at first */
        fun create(context: Context, model: CustomTheme): Intent = edit(context, model).putExtra(IS_NEW, true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityEditThemeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, false)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()
        setTitle(if (isNew) R.string.customize_theme_activity_create_theme_label else R.string.customize_theme_activity_label)

        @Suppress("DEPRECATION")
        original = intent.getSerializableExtra(THEME) as CustomTheme
        @Suppress("DEPRECATION")
        edited = savedInstanceState?.getSerializable(THEME) as CustomTheme? ?: original.copy()
        binding.values.adapter = Values()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putSerializable(THEME, edited)
    }

    private fun leave() {
        if (edited.name == original.name && edited.looksLike(original) && ThemeItem.USES.all { it.isSame(edited, original) }) {
            finish()
            return
        }
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.account_settings_discard)
            .setPositiveButton(R.string.discard_dialog_button) { _, _ -> finish() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun save() = saver.save(edited, original.name.takeUnless { isNew }) {
        Toast.makeText(applicationContext, R.string.saved, Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.edit_theme, menu)
        applyMenuItemTheme(menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> leave()
            R.id.action_preview_theme -> startActivity(ThemePreviewActivity.intent(this, edited))
            R.id.action_save_theme -> save()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
    }

    /** The name and everything that the theme decides. */
    private inner class Values : RecyclerView.Adapter<Row>() {
        private val rows = buildList<(Row) -> Unit> {
            add { it.showName() }
            ThemeItem.USES.forEach { use -> add { it.showChoice(use) } }
            ThemeItem.COLORS.forEach { color -> add { it.showColor(color) } }
            ThemeItem.BARS.forEach { bar -> add { it.showChoice(bar) } }
        }

        override fun getItemCount() = rows.size

        override fun onCreateViewHolder(parent: ViewGroup, type: Int) =
            Row(ItemThemeValueBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(row: Row, position: Int) = rows[position](row)
    }

    private inner class Row(private val views: ItemThemeValueBinding) : RecyclerView.ViewHolder(views.root) {
        init {
            views.title.setTextColor(theme.primaryTextColor)
            views.explanation.setTextColor(theme.secondaryTextColor)
            typeface?.let { Utils.setFontToAllTextViews(views.root, it) }
        }

        fun showName() {
            show(edited.name, R.string.theme_name_description, hasColor = false, hasChoice = false)
            itemView.setOnClickListener {
                saver.askForName(edited.name) { name ->
                    edited.name = name
                    showName()
                }
            }
        }

        fun showChoice(item: ThemeItem<Boolean>) {
            show(getString(item.title), item.explanation, hasColor = false, hasChoice = true)
            views.choice.isChecked = item.field.get(edited)
            itemView.setOnClickListener {
                views.choice.toggle()
                item.field.set(edited, views.choice.isChecked)
            }
        }

        fun showColor(item: ThemeItem<Int>) {
            show(getString(item.title), item.explanation, hasColor = true, hasChoice = false)
            views.color.background = ColorDot.create(itemView.context, item.field.get(edited), theme.secondaryTextColor)
            itemView.setOnClickListener {
                ColorPickerDialog.show(this@EditThemeActivity, item.title, item.field.get(edited)) { color ->
                    item.field.set(edited, color)
                    showColor(item)
                }
            }
        }

        private fun show(title: String, @StringRes explanation: Int, hasColor: Boolean, hasChoice: Boolean) {
            views.title.text = title
            views.explanation.isVisible = explanation != 0
            if (explanation != 0) {
                views.explanation.setText(explanation)
            }
            views.color.isInvisible = !hasColor
            views.choice.isVisible = hasChoice
        }
    }
}
