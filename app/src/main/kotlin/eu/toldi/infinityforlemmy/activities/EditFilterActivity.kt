package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.CompoundButton
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.descendants
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter
import eu.toldi.infinityforlemmy.bottomsheetfragments.FilterPlaceBottomSheetFragment
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityEditFilterBinding
import eu.toldi.infinityforlemmy.events.FiltersChangedEvent
import eu.toldi.infinityforlemmy.filter.CommentFilter
import eu.toldi.infinityforlemmy.filter.Filter
import eu.toldi.infinityforlemmy.filter.FilterPlace
import eu.toldi.infinityforlemmy.filter.PostFilter
import eu.toldi.infinityforlemmy.utils.FilterList
import eu.toldi.infinityforlemmy.utils.Utils
import org.greenrobot.eventbus.EventBus
import java.util.concurrent.Executor
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException
import javax.inject.Inject
import javax.inject.Named
import kotlin.reflect.KMutableProperty0

/** Makes a filter for posts or comments, or changes one. */
class EditFilterActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var executor: Executor

    private lateinit var binding: ActivityEditFilterBinding
    private lateinit var placeRows: ThingListAdapter<FilterPlace>
    /** The filter without what the user changed here. */
    private lateinit var original: Filter
    /** The name under which the filter is stored; null for a new one. */
    private var storedName: String? = null
    /** Whether this is only about the conditions for the posts on the screen before this one. */
    private var isTemporary = false
    private var places = listOf<FilterPlace>()
    /** The names of the groups by their ids. */
    private var groups = mapOf<String, String>()

    val isForComments get() = original is CommentFilter

    private val pickExcludedCommunities = picker(CommunityPickerActivity.EXTRA_COMMUNITIES) {
        binding.excludedCommunities.content = it.joinToString(",")
    }
    private val pickExcludedPeople = picker(SearchActivity.RETURN_EXTRA_SELECTED_USERNAMES) {
        binding.excludedPeople.content = FilterList.add(binding.excludedPeople.content, it.joinToString(","))
    }
    private val pickCommunities = picker(CommunityPickerActivity.EXTRA_COMMUNITIES) { names ->
        places = places.filter { it.kind != FilterPlace.Kind.COMMUNITY }
        add(names.map { FilterPlace(FilterPlace.Kind.COMMUNITY, it) })
    }
    private val pickPeople = picker(SearchActivity.RETURN_EXTRA_SELECTED_USERNAMES) { names ->
        add(names.map { FilterPlace(FilterPlace.Kind.PERSON, it) })
    }
    private val pickGroup = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringExtra(GroupSelectionActivity.EXTRA_RETURN_ID)?.let { add(listOf(FilterPlace(FilterPlace.Kind.GROUP, it))) }
    }

    /** Turns the conditions for one feed into a filter. The feed then goes on with them. */
    private val saveConditions = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            apply()
        }
    }

    private fun picker(names: String, use: (List<String>) -> Unit) =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.getStringArrayListExtra(names)?.let(use)
        }

    companion object {
        /** The filter, both for this screen and in the result of one that was opened with [conditions]. */
        const val EXTRA_FILTER = "filter"
        private const val EXTRA_ORIGINAL = "original"
        private const val EXTRA_STORED_NAME = "stored_name"
        private const val EXTRA_IS_TEMPORARY = "is_temporary"
        private const val EDITED_STATE = "edited"

        private fun intent(context: Context, filter: Filter, original: Filter) =
            Intent(context, EditFilterActivity::class.java).putExtra(EXTRA_FILTER, filter).putExtra(EXTRA_ORIGINAL, original)

        /** @param filter what the new filter is like at first */
        fun create(context: Context, filter: Filter): Intent = intent(context, filter, filter)

        /** @param additions a filter with more lists for this one, or null */
        fun edit(context: Context, filter: Filter, additions: Filter?): Intent =
            intent(context, filter.copy().apply { additions?.let(::add) }, filter).putExtra(EXTRA_STORED_NAME, filter.name)

        /** To change the conditions of a filter that is not stored, unless the user decides to do that. */
        @JvmStatic
        fun conditions(context: Context, filter: PostFilter): Intent = create(context, filter).putExtra(EXTRA_IS_TEMPORARY, true)

        private var TextInputLayout.content: String
            get() = editText!!.text.toString()
            set(text) = editText!!.setText(text)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityEditFilterBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()

        @Suppress("DEPRECATION")
        original = (savedInstanceState?.getSerializable(EXTRA_ORIGINAL) ?: intent.getSerializableExtra(EXTRA_ORIGINAL)) as Filter
        storedName = intent.getStringExtra(EXTRA_STORED_NAME)
        isTemporary = intent.getBooleanExtra(EXTRA_IS_TEMPORARY, false)
        setTitle(when {
            isTemporary -> R.string.filter_posts
            isForComments -> R.string.customize_comment_filter_activity_label
            else -> R.string.customize_post_filter_activity_label
        })
        binding.name.isVisible = !isTemporary
        binding.placesSection.isVisible = !isTemporary
        binding.postConditions.isVisible = !isForComments
        binding.name.hint = getString(if (isForComments) R.string.comment_filter_name_hint else R.string.post_filter_name_hint)
        binding.excludedWords.hint = getString(if (isForComments) R.string.excludes_strings_hint else R.string.title_excludes_strings_hint)

        placeRows = ThingListAdapter(this, theme, theme.primaryTextColor, null, PlaceContent())
        binding.places.adapter = placeRows
        binding.addPlace.setOnClickListener { FilterPlaceBottomSheetFragment().show(supportFragmentManager, null) }
        binding.excludedPeople.setEndIconOnClickListener { pickExcludedPeople.launch(searchPeople()) }
        binding.excludedCommunities.setEndIconOnClickListener {
            pickExcludedCommunities.launch(CommunityPickerActivity.intent(this, FilterList.split(binding.excludedCommunities.content)))
        }
        database.communityGroupDao().observeAll().observe(this) {
            groups = it.associate { group -> group.id to group.name }
            placeRows.show(places)
        }

        @Suppress("DEPRECATION")
        show((savedInstanceState?.getSerializable(EDITED_STATE) ?: intent.getSerializableExtra(EXTRA_FILTER)) as Filter)
        if (original.name.isEmpty() && !isTemporary) {
            proposeName()
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
    }

    private fun searchPeople() = Intent(this, SearchActivity::class.java)
        .putExtra(SearchActivity.EXTRA_SEARCH_ONLY_USERS, true).putExtra(SearchActivity.EXTRA_IS_MULTI_SELECTION, true)

    private fun proposeName() = executor.execute {
        val dao = database.filterDao()
        val names = (if (isForComments) dao.commentFilters else dao.postFilters).map { it.name }
        val name = generateSequence(names.size + 1) { it + 1 }.map { getString(R.string.filter_default_name, it) }.first { it !in names }
        runOnUiThread {
            original = original.copy().also { it.name = name }
            if (binding.name.content.isEmpty()) {
                binding.name.content = name
            }
        }
    }

    // What the form shows

    private fun texts(filter: Filter): List<Pair<TextInputLayout, KMutableProperty0<String>>> =
        listOf(binding.name to filter::name, binding.excludedWords to filter::excludedWords, binding.excludedPeople to filter::excludedPeople) +
                if (filter is PostFilter) listOf(
                    binding.excludedPattern to filter::excludedPattern,
                    binding.excludedCommunities to filter::excludedCommunities,
                    binding.excludedWebsites to filter::excludedWebsites,
                    binding.requiredWords to filter::requiredWords,
                    binding.requiredPattern to filter::requiredPattern,
                    binding.requiredWebsites to filter::requiredWebsites,
                ) else emptyList()

    private fun limits(filter: Filter): List<Pair<TextInputLayout, KMutableProperty0<Int?>>> =
        listOf(binding.minScore to filter::minScore, binding.maxScore to filter::maxScore) +
                if (filter is PostFilter) listOf(binding.minComments to filter::minComments, binding.maxComments to filter::maxComments)
                else emptyList()

    private fun types(): Map<PostFilter.Type, CompoundButton> = mapOf(
        PostFilter.Type.TEXT to binding.text, PostFilter.Type.LINK to binding.link, PostFilter.Type.IMAGE to binding.image,
        PostFilter.Type.GIF to binding.gif, PostFilter.Type.VIDEO to binding.video, PostFilter.Type.GALLERY to binding.gallery,
    )

    private fun show(filter: Filter) {
        texts(filter).forEach { (field, value) -> field.content = value.get() }
        limits(filter).forEach { (field, value) -> field.content = value.get()?.toString().orEmpty() }
        if (filter is PostFilter) {
            types().forEach { (type, box) -> box.isChecked = !filter.excludes(type) }
            binding.onlyNsfw.isChecked = filter.onlyNsfw
        }
        showPlaces(FilterPlace.read(filter.places))
    }

    private fun showPlaces(chosen: List<FilterPlace>) {
        places = chosen
        placeRows.show(chosen)
    }

    /** The filter as the form shows it. Numbers that cannot be read are left out. */
    private fun read(): Filter {
        val filter = original.copy()
        texts(filter).forEach { (field, value) -> value.set(field.content.trim()) }
        limits(filter).forEach { (field, value) -> value.set(field.content.trim().toIntOrNull()) }
        if (filter is PostFilter) {
            filter.excludedTypes = ""
            types().filterValues { !it.isChecked }.keys.forEach(filter::exclude)
            filter.onlyNsfw = binding.onlyNsfw.isChecked
        }
        filter.places = FilterPlace.write(places)
        return filter
    }

    /** Whether the form can be used as it is. Otherwise, it shows what is wrong. */
    private fun isValid(): Boolean {
        val filter = read()
        val problems = HashMap<TextInputLayout, String>()
        if (filter.name.isEmpty() && !isTemporary) {
            problems[binding.name] = getString(if (isForComments) R.string.comment_filter_requires_a_name else R.string.post_filter_requires_a_name)
        }
        for ((field, value) in limits(filter)) {
            if (value.get() == null && field.content.isNotBlank()) {
                problems[field] = getString(R.string.filter_number_invalid)
            }
        }
        for (field in listOf(binding.excludedPattern, binding.requiredPattern)) {
            try {
                Pattern.compile(field.content)
            } catch (e: PatternSyntaxException) {
                problems[field] = getString(R.string.invalid_regex)
            }
        }
        (texts(filter) + limits(filter)).forEach { (field, _) -> field.error = problems[field] }
        problems.keys.firstOrNull()?.requestFocus()
        return problems.isEmpty()
    }

    // Where the filter applies

    /** Lets the user pick some of a kind. */
    fun pick(kind: FilterPlace.Kind) = when (kind) {
        FilterPlace.Kind.COMMUNITY -> pickCommunities.launch(CommunityPickerActivity.intent(this,
            places.filter { it.kind == FilterPlace.Kind.COMMUNITY }.mapNotNull { it.name }))
        FilterPlace.Kind.PERSON -> pickPeople.launch(searchPeople())
        FilterPlace.Kind.GROUP -> pickGroup.launch(Intent(this, GroupSelectionActivity::class.java))
        else -> add(listOf(FilterPlace(kind)))
    }

    /** Adds places. Those that include others replace them, and the other way round. */
    fun add(added: List<FilterPlace>) {
        val isEverywhere = added.any { it.kind == FilterPlace.Kind.EVERYWHERE }
        val kept = places.filter { place ->
            !isEverywhere && place.kind != FilterPlace.Kind.EVERYWHERE
                    && added.none { it.kind == place.kind && (it.name == null) != (place.name == null) }
        }
        showPlaces((kept + added).distinct())
    }

    // Leaving

    private fun leave() {
        if (read().isSame(original)) {
            finish()
            return
        }
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.account_settings_discard)
            .setPositiveButton(R.string.discard_dialog_button) { _, _ -> finish() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Uses the conditions for the posts on the screen before this one. */
    private fun apply() {
        if (isValid()) {
            setResult(RESULT_OK, Intent().putExtra(EXTRA_FILTER, read()))
            finish()
        }
    }

    private fun save() {
        if (!isValid()) {
            return
        }
        val filter = read()
        if (isTemporary) {
            saveConditions.launch(create(this, filter))
            return
        }
        executor.execute {
            val isSaved = database.filterDao().save(filter, storedName)
            runOnUiThread {
                if (isSaved) {
                    EventBus.getDefault().post(FiltersChangedEvent(filter))
                    setResult(RESULT_OK)
                    finish()
                } else {
                    binding.name.error = getString(R.string.duplicate_post_filter_dialog_title, filter.name)
                    binding.name.requestFocus()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putSerializable(EXTRA_ORIGINAL, original)
        outState.putSerializable(EDITED_STATE, read())
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.edit_filter_activity, menu)
        menu.findItem(R.id.action_apply_edit_filter_activity).isVisible = isTemporary
        applyMenuItemTheme(menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> leave()
            R.id.action_apply_edit_filter_activity -> apply()
            R.id.action_save_edit_filter_activity -> save()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        val textColor = ColorStateList.valueOf(theme.primaryTextColor)
        for (view in binding.form.descendants) {
            when (view) {
                is TextInputLayout -> {
                    view.boxStrokeColor = theme.primaryTextColor
                    view.defaultHintTextColor = textColor
                    view.editText?.setTextColor(textColor)
                    view.setEndIconTintList(ColorStateList.valueOf(theme.primaryIconColor))
                }
                is CompoundButton -> view.setTextColor(textColor)
            }
        }
        binding.addPlace.setTextColor(textColor)
        binding.addPlace.compoundDrawableTintList = ColorStateList.valueOf(theme.primaryIconColor)
        binding.namesHint.setTextColor(theme.secondaryTextColor)
        binding.placesHeading.setTextColor(theme.colorAccent)
        ViewCompat.setAccessibilityHeading(binding.placesHeading, true)
        if (typeface != null) {
            Utils.setFontToAllTextViews(binding.root, typeface)
        }
    }

    private inner class PlaceContent : ThingListAdapter.Content<FilterPlace>() {
        override fun getId(place: FilterPlace): Any = place

        override fun getName(place: FilterPlace): String = place.describe(this@EditFilterActivity, groups)

        override fun hasIcons() = false

        override fun getButtonIcon(place: FilterPlace): Int = R.drawable.ic_delete_24dp

        override fun getButtonText(place: FilterPlace): Int = R.string.remove_filter_place

        override fun getButtonColor(): Int = theme.primaryIconColor

        override fun onButton(place: FilterPlace) = showPlaces(places - place)

        override fun onOpen(place: FilterPlace?) {
        }
    }
}
