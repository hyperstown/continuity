package eu.toldi.infinityforlemmy.activities

import android.content.SharedPreferences
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.account.UploadedImage
import eu.toldi.infinityforlemmy.account.UploadedMediaAdapter
import eu.toldi.infinityforlemmy.account.UploadedMediaModel
import eu.toldi.infinityforlemmy.account.UploadedMediaModel.Deletion
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityUploadedMediaBinding
import eu.toldi.infinityforlemmy.media.Media
import eu.toldi.infinityforlemmy.utils.LemmyFormModel
import eu.toldi.infinityforlemmy.utils.LemmyFormModel.State
import eu.toldi.infinityforlemmy.utils.MediaKind
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import javax.inject.Inject
import javax.inject.Named
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** What the signed-in user has uploaded to their instance, to look at it, to use its addresses or to delete it. */
class UploadedMediaActivity : BaseActivity() {
    @Inject @field:Named("no_oauth") lateinit var clients: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var account: SharedPreferences
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private lateinit var binding: ActivityUploadedMediaBinding
    private lateinit var instance: HttpUrl
    private lateinit var adapter: UploadedMediaAdapter
    /** Whether the list shows what the model has. Finding out what has changed takes a moment. */
    private var isListCurrent = true
    private val model by lazy { ViewModelProvider(this)[UploadedMediaModel::class.java] }
    private val stopSelecting = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = model.stopSelecting()
    }

    private companion object {
        /** How many files before and after the opened one the viewer gets. Android limits how much a screen can be given. */
        const val NEIGHBOURS = 100
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        val token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        val address = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null)
        if (token.isNullOrEmpty() || address.isNullOrEmpty()) {
            finish()
            return
        }
        binding = ActivityUploadedMediaBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, false)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()
        onBackPressedDispatcher.addCallback(this, stopSelecting)

        instance = address.toHttpUrl()
        model.start(clients.forAccount(address, token))
        adapter = UploadedMediaAdapter(this, instance, ::onTapped, model::toggle)
        showList()
        model.items.observe(this) { showItems() }
        model.selected.observe(this) {
            stopSelecting.isEnabled = it != null
            title = if (it == null) getString(R.string.uploads) else getString(R.string.selected_count, it.size)
            showItems()
        }
        model.state.observe(this) {
            showState()
            if (it == State.ERROR && model.items.value!!.isNotEmpty()) {
                showMessage(getString(R.string.uploads_more_failed), R.string.retry, model::loadMore)
            }
        }
        model.deletion.observe(this) {
            if (it != null) {
                showDeletion(it)
                model.deletion.value = null
            }
        }
    }

    private fun showList() {
        val layout = adapter.createLayout(maxOf(3, resources.configuration.screenWidthDp / 130))
        binding.list.layoutManager = layout
        binding.list.adapter = adapter
        binding.list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(list: RecyclerView, dx: Int, dy: Int) = loadMore(layout)
        })
        // Large screens may still have room for more.
        binding.list.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> binding.list.post { loadMore(layout) } }
        binding.refresh.setOnRefreshListener { model.refresh() }
        binding.status.setOnClickListener { model.loadMore() }
    }

    private fun loadMore(layout: GridLayoutManager) {
        // After a failure, only the user asks again.
        if (isListCurrent && model.state.value == State.READY && layout.findLastVisibleItemPosition() >= adapter.itemCount - 4 * layout.spanCount) {
            model.loadMore()
        }
    }

    private fun showItems() {
        isListCurrent = false
        adapter.show(model.items.value!!, model.selected.value) { isListCurrent = true }
        showState()
        invalidateOptionsMenu()
    }

    private fun showState() {
        val state = model.state.value
        binding.refresh.isRefreshing = state == State.LOADING || state == State.BUSY
        binding.status.isVisible = model.items.value!!.isEmpty() && (state == State.ERROR || model.isComplete)
        binding.status.isClickable = state == State.ERROR
        binding.status.setText(when {
            state == State.ERROR -> R.string.uploads_failed
            model.isUnsupported -> R.string.uploads_unsupported
            else -> R.string.uploads_empty
        })
    }

    private fun showMessage(text: String, action: Int = 0, onAction: () -> Unit = {}) {
        val bar = Snackbar.make(binding.root, text, Snackbar.LENGTH_LONG)
        if (action != 0) {
            bar.setAction(action) { onAction() }
        }
        applySnackBarTheme(bar)
        bar.show()
    }

    private fun onTapped(item: UploadedImage) = if (model.selected.value == null) open(item) else model.toggle(item)

    /** Shows it large, with its neighbours on the pages before and after it. */
    private fun open(item: UploadedImage) {
        val items = model.items.value!!
        val position = items.indexOf(item)
        val first = maxOf(0, position - NEIGHBOURS)
        val media = items.subList(first, minOf(items.size, position + NEIGHBOURS + 1)).map {
            val address = it.url(instance)
            val kind = MediaKind.of(null, address).takeIf { kind -> kind != MediaKind.NONE } ?: MediaKind.IMAGE
            Media(address, kind, it.alias, UploadedMediaAdapter.describeTime(it))
        }
        startActivity(MediaActivity.intent(this, media, position - first, getString(R.string.uploads), media.size < items.size || !model.isComplete))
    }

    private fun askToDelete() {
        // More may be selected while the user reads this, because the rest of the list is still on its way.
        val files = model.getSelected()
        val count = files.size
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(resources.getQuantityString(R.plurals.uploads_delete, count, count))
            .setMessage(R.string.uploads_delete_message)
            .setPositiveButton(R.string.delete) { _, _ -> model.delete(files) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeletion(deletion: Deletion) {
        val problem = deletion.problem
        showMessage(if (problem == null) resources.getQuantityString(R.plurals.uploads_deleted, deletion.deleted, deletion.deleted)
            else resources.getQuantityString(R.plurals.uploads_not_deleted, deletion.failed, deletion.failed, LemmyFormModel.describe(this, problem)))
    }

    /** The addresses of what is selected, one in each line. */
    private fun getLinks() = model.getSelected().joinToString("\n") { it.url(instance) }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.uploaded_media, menu)
        applyMenuItemTheme(menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val selected = model.selected.value
        for (item in listOf(R.id.action_copy_links, R.id.action_delete, R.id.action_share_links)) {
            menu.findItem(item).isVisible = !selected.isNullOrEmpty()
        }
        menu.findItem(R.id.action_select).isVisible = selected == null && model.items.value!!.isNotEmpty()
        menu.findItem(R.id.action_select_all).isVisible = selected != null
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> onBackPressedDispatcher.onBackPressed()
            R.id.action_select -> model.startSelecting()
            R.id.action_select_all -> model.selectAll()
            R.id.action_copy_links -> {
                copyText(getLinks())
                model.stopSelecting()
            }
            R.id.action_share_links -> shareText(getLinks())
            R.id.action_delete -> askToDelete()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        binding.refresh.setProgressBackgroundColorSchemeColor(theme.circularProgressBarBackground)
        binding.refresh.setColorSchemeColors(theme.colorAccent)
        binding.status.setTextColor(theme.primaryTextColor)
        typeface?.let(binding.status::setTypeface)
    }
}
