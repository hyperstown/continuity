package eu.toldi.infinityforlemmy.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.adapters.ThingListAdapter
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityEditGroupBinding
import eu.toldi.infinityforlemmy.groups.CommunityGroup
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.json.JSONObject
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named

/** Makes a group of communities, or changes one. */
class EditGroupActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var executor: Executor

    private lateinit var binding: ActivityEditGroupBinding
    private lateinit var adapter: ThingListAdapter<String>
    /** The group as it is stored; null until it is known. */
    private var group: CommunityGroup? = null
    private var communities = listOf<String>()
    private var followed = mapOf<String, SubscribedSubredditData>()

    private val pickCommunities = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data?.getStringArrayListExtra(CommunityPickerActivity.EXTRA_COMMUNITIES)
        if (result.resultCode == Activity.RESULT_OK && picked != null) {
            showCommunities(picked)
        }
    }

    companion object {
        private const val EXTRA_GROUP_ID = "group"
        private const val GROUP_STATE = "group"
        private const val EDITED_STATE = "edited"

        @JvmStatic
        fun create(context: Context): Intent = Intent(context, EditGroupActivity::class.java)

        @JvmStatic
        fun edit(context: Context, groupId: String): Intent = create(context).putExtra(EXTRA_GROUP_ID, groupId)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityEditGroupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()

        val account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        val owner = account ?: "-"
        val id = intent.getStringExtra(EXTRA_GROUP_ID)
        setTitle(if (id == null) R.string.create_multi_reddit_activity_label else R.string.edit_multi_reddit_activity_label)
        if (account == null) {
            for (field in listOf(binding.name, binding.description)) {
                field.imeOptions = field.imeOptions or EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING
            }
        }

        adapter = ThingListAdapter(this, theme, theme.primaryTextColor, null, CommunityContent())
        binding.communities.layoutManager = LinearLayoutManager(this)
        binding.communities.adapter = adapter
        binding.addCommunities.setOnClickListener {
            pickCommunities.launch(CommunityPickerActivity.intent(this, communities))
        }
        // The pictures and titles of the communities, as far as this device knows them.
        database.subscribedSubredditDao().getAllSubscribedSubredditsWithSearchQuery(owner, "").observe(this) { known ->
            followed = known.associateBy { it.qualified_name.lowercase() }
            adapter.show(communities)
        }

        val edited = savedInstanceState?.getString(EDITED_STATE)
        if (edited != null) {
            group = CommunityGroup.fromJson(JSONObject(savedInstanceState.getString(GROUP_STATE)!!))
            show(CommunityGroup.fromJson(JSONObject(edited)))
        } else if (id == null) {
            group = CommunityGroup.create(owner)
        } else {
            executor.execute {
                val stored = database.communityGroupDao().find(owner, id)
                runOnUiThread {
                    group = stored
                    if (stored == null) finish() else show(stored)
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
    }

    private fun show(shown: CommunityGroup) {
        binding.name.setText(shown.name)
        binding.description.setText(shown.description)
        showCommunities(shown.listCommunities())
    }

    private fun showCommunities(names: List<String>) {
        communities = names
        adapter.show(names)
    }

    /** The group as the user has changed it so far. */
    private fun edited(): CommunityGroup? =
        group?.change(binding.name.text.toString().trim(), binding.description.text.toString().trim(), communities)

    private fun leave() {
        val stored = group
        if (stored == null || stored.toJson().toString() == edited()?.toJson().toString()) {
            finish()
            return
        }
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.account_settings_discard)
            .setPositiveButton(R.string.discard_dialog_button) { _, _ -> finish() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun save() {
        val changed = edited() ?: return
        if (changed.name.isEmpty()) {
            Snackbar.make(binding.root, R.string.no_multi_reddit_name, Snackbar.LENGTH_SHORT).show()
            return
        }
        executor.execute {
            database.communityGroupDao().save(changed)
            runOnUiThread { finish() }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(GROUP_STATE, group?.toJson()?.toString())
        outState.putString(EDITED_STATE, edited()?.toJson()?.toString())
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.edit_group_activity, menu)
        applyMenuItemTheme(menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        android.R.id.home -> {
            leave()
            true
        }
        R.id.action_save_edit_group_activity -> {
            save()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        for (text in listOf(binding.name, binding.description, binding.addCommunities)) {
            text.setTextColor(theme.primaryTextColor)
            text.setHintTextColor(theme.secondaryTextColor)
            typeface?.let(text::setTypeface)
        }
        binding.addCommunities.compoundDrawableTintList = ColorStateList.valueOf(theme.primaryIconColor)
        binding.nameDivider.setBackgroundColor(theme.dividerColor)
        binding.descriptionDivider.setBackgroundColor(theme.dividerColor)
    }

    private inner class CommunityContent : ThingListAdapter.Content<String>() {
        private fun find(name: String) = followed[name.lowercase()]

        override fun getId(thing: String): Any = thing.lowercase()

        override fun getName(thing: String): String = find(thing)?.name ?: LemmyUtils.splitFullName(thing)[0]

        override fun getDetail(thing: String): String = thing

        override fun getIconUrl(thing: String): String? = find(thing)?.iconUrl

        override fun getButtonIcon(thing: String): Int = R.drawable.ic_delete_24dp

        override fun getButtonText(thing: String): Int = R.string.remove_community_from_group

        override fun getButtonColor(): Int = theme.primaryIconColor

        override fun onButton(thing: String) = showCommunities(communities - thing)

        override fun onOpen(thing: String?) {
            if (thing != null) {
                startActivity(ViewSubredditDetailActivity.intent(this@EditGroupActivity, thing))
            }
        }
    }
}
