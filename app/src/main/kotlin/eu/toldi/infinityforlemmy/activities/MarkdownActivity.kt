package eu.toldi.infinityforlemmy.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityMarkdownBinding
import eu.toldi.infinityforlemmy.markdown.MarkdownBlocks
import javax.inject.Inject
import javax.inject.Named

/** A text as everybody will see it: one that is being written, or the description of a community. */
class MarkdownActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private lateinit var page: ActivityMarkdownBinding

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_CAN_SEND = "can_send"

        /** A text that is being written. The user can decide to send it, which gives [Activity.RESULT_OK]. */
        fun preview(context: Context, text: String): Intent =
            show(context, context.getString(R.string.action_preview), text).putExtra(EXTRA_CAN_SEND, true)

        fun show(context: Context, title: String, text: String): Intent =
            Intent(context, MarkdownActivity::class.java).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        page = ActivityMarkdownBinding.inflate(layoutInflater)
        setContentView(page.root)
        val side = page.blocks.paddingLeft
        drawBehindSystemBars(page.root, false) { bars ->
            setMargins(page.toolbar, bars.left, bars.top, bars.right, IGNORE_MARGIN)
            page.blocks.setPadding(side + bars.left, side, side + bars.right, side + bars.bottom)
        }
        setSupportActionBar(page.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = intent.getStringExtra(EXTRA_TITLE)
        applyCustomTheme()
        addOnOffsetChangedListener(page.appbar)
        enableSwipeRightToGoBack()
        MarkdownBlocks(this, page.blocks, settings, theme).show(intent.getStringExtra(EXTRA_TEXT).orEmpty())
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (intent.getBooleanExtra(EXTRA_CAN_SEND, false)) {
            menuInflater.inflate(R.menu.composer, menu)
            menu.removeItem(R.id.action_preview)
            applyMenuItemTheme(menu)
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        android.R.id.home -> {
            finish()
            true
        }
        R.id.action_send -> {
            setResult(Activity.RESULT_OK)
            finish()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        page.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(page.appbar, null, page.toolbar)
    }
}
