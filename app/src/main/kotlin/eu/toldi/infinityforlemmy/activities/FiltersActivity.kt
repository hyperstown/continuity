package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.MenuItem
import androidx.core.view.isVisible
import androidx.lifecycle.LiveData
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityFiltersBinding
import eu.toldi.infinityforlemmy.events.FiltersChangedEvent
import eu.toldi.infinityforlemmy.filter.CommentFilter
import eu.toldi.infinityforlemmy.filter.Filter
import eu.toldi.infinityforlemmy.filter.FilterPlace
import eu.toldi.infinityforlemmy.filter.PostFilter
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named

/** The user's filters for posts, or those for comments. */
class FiltersActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var executor: Executor

    private lateinit var binding: ActivityFiltersBinding
    private lateinit var adapter: ThingListAdapter<Filter>
    private var isForComments = false
    /** What to add to the filter that the user chooses here; null if the user looks after the filters. */
    private var additions: Filter? = null
    private var filters = listOf<Filter>()
    /** The names of the groups by their ids. */
    private var groups = mapOf<String, String>()

    companion object {
        private const val EXTRA_FOR_COMMENTS = "for_comments"
        private const val EXTRA_ADDITIONS = "additions"

        @JvmStatic
        fun posts(context: Context): Intent = Intent(context, FiltersActivity::class.java)

        @JvmStatic
        fun comments(context: Context): Intent = posts(context).putExtra(EXTRA_FOR_COMMENTS, true)

        /** Lets the user choose a filter, and opens it with the lists of another one added to its own. */
        @JvmStatic
        fun add(context: Context, additions: Filter): Intent =
            posts(context).putExtra(EXTRA_ADDITIONS, additions).putExtra(EXTRA_FOR_COMMENTS, additions is CommentFilter)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityFiltersBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, false)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()

        @Suppress("DEPRECATION")
        additions = intent.getSerializableExtra(EXTRA_ADDITIONS) as Filter?
        isForComments = intent.getBooleanExtra(EXTRA_FOR_COMMENTS, false)
        setTitle(when {
            additions != null -> R.string.choose_filter
            isForComments -> R.string.comment_filter_preference_activity_label
            else -> R.string.post_filter_preference_activity_label
        })
        binding.empty.setText(if (isForComments) R.string.no_comment_filters else R.string.no_post_filters)
        binding.create.contentDescription =
            getString(if (isForComments) R.string.content_description_create_comment_filter else R.string.content_description_create_post_filter)
        binding.create.setOnClickListener { open(null) }
        adapter = ThingListAdapter(this, theme, theme.primaryTextColor, null, Content())
        binding.filters.adapter = adapter

        val stored: LiveData<out List<Filter>> =
            if (isForComments) database.filterDao().observeCommentFilters() else database.filterDao().observePostFilters()
        stored.observe(this) {
            filters = it
            binding.empty.isVisible = it.isEmpty()
            if (it.isEmpty() && additions != null) open(null) else adapter.show(it)
        }
        database.communityGroupDao().observeAll().observe(this) {
            groups = it.associate { group -> group.id to group.name }
            adapter.show(filters)
        }
    }

    /** @param filter null for a new one */
    private fun open(filter: Filter?) {
        startActivity(if (filter == null) {
            EditFilterActivity.create(this, additions ?: if (isForComments) CommentFilter() else PostFilter())
        } else {
            EditFilterActivity.edit(this, filter, additions)
        })
        if (additions != null) {
            finish()
        }
    }

    private fun askToDelete(filter: Filter) {
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(getString(R.string.delete_filter, filter.name))
            .setPositiveButton(R.string.delete) { _, _ ->
                executor.execute {
                    database.filterDao().delete(filter)
                    runOnUiThread { EventBus.getDefault().post(FiltersChangedEvent(null)) }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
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
        binding.empty.setTextColor(theme.secondaryTextColor)
        typeface?.let(binding.empty::setTypeface)
    }

    private inner class Content : ThingListAdapter.Content<Filter>() {
        override fun getId(filter: Filter): Any = filter.name

        override fun getName(filter: Filter): String = filter.name

        override fun getDetail(filter: Filter): String {
            val places = FilterPlace.read(filter.places)
            return if (places.isEmpty()) getString(R.string.filter_without_places)
                else places.joinToString(" · ") { it.describe(this@FiltersActivity, groups) }
        }

        override fun hasIcons() = false

        override fun getButtonIcon(filter: Filter): Int = if (additions == null) R.drawable.ic_delete_24dp else 0

        override fun getButtonText(filter: Filter): Int = R.string.delete

        override fun getButtonColor(): Int = theme.primaryIconColor

        override fun onButton(filter: Filter) = askToDelete(filter)

        override fun onOpen(filter: Filter?) = open(filter)
    }
}
