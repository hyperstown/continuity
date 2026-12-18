package eu.toldi.infinityforlemmy.activities

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.account.LemmyAccountSettings
import eu.toldi.infinityforlemmy.account.LemmyLanguage
import eu.toldi.infinityforlemmy.community.CommunityForm
import eu.toldi.infinityforlemmy.community.CommunityManagementAPI
import eu.toldi.infinityforlemmy.community.CommunityModerator
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityCommunityEditorBinding
import eu.toldi.infinityforlemmy.utils.LemmyFormModel
import eu.toldi.infinityforlemmy.utils.LemmyMediaUploader
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import org.json.JSONObject
import retrofit2.Retrofit
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named

/** Creates a community, or lets its moderators edit it and manage the moderator team. */
class CommunityEditorActivity : BaseActivity() {
    @Inject @field:Named("no_oauth") lateinit var holder: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var account: SharedPreferences
    @Inject @field:Named("default") lateinit var prefs: SharedPreferences
    @Inject lateinit var colors: CustomThemeWrapper
    @Inject lateinit var executor: Executor
    private lateinit var binding: ActivityCommunityEditorBinding
    private lateinit var model: CommunityEditorModel
    private var populated = -1
    private var pickingIcon = true

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.upload(uri, pickingIcon, contentResolver, executor)
    }

    companion object {
        private const val EXTRA_COMMUNITY = "community"

        @JvmStatic
        fun create(context: Context): Intent = Intent(context, CommunityEditorActivity::class.java)

        @JvmStatic
        fun edit(context: Context, communityId: Int): Intent =
            Intent(context, CommunityEditorActivity::class.java).putExtra(EXTRA_COMMUNITY, communityId)
    }

    private fun owner(): String = account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null).orEmpty() +
            "|" + account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityCommunityEditorBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val communityId = intent.getIntExtra(EXTRA_COMMUNITY, 0)
        setTitle(if (communityId > 0) R.string.community_editor_edit else R.string.community_editor_create)
        applyCustomTheme()

        val token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        val instance = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null)
        if (token.isNullOrEmpty() || instance.isNullOrEmpty()) {
            Toast.makeText(this, R.string.login_first, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (savedInstanceState != null && savedInstanceState.getString("owner") != owner()) {
            finish()
            return
        }
        intent.putExtra("owner", owner())
        populated = savedInstanceState?.getInt("populated", -1) ?: -1
        pickingIcon = savedInstanceState?.getBoolean("picking_icon", true) ?: true

        model = ViewModelProvider(this)[CommunityEditorModel::class.java]
        model.start(holder.forAccount(instance, token), token, communityId)

        binding.name.visibility = if (communityId > 0) View.GONE else View.VISIBLE
        binding.nameHint.visibility = binding.name.visibility
        binding.status.setOnClickListener { if (model.state.value == LemmyFormModel.State.ERROR) model.load() }
        binding.icon.setOnClickListener { chooseImage(true) }
        binding.banner.setOnClickListener { chooseImage(false) }
        binding.languages.setOnClickListener { chooseLanguages() }
        binding.addModerator.setOnClickListener { addModerator() }
        binding.transfer.setOnClickListener { transfer() }
        binding.delete.setOnClickListener { delete() }

        model.state.observe(this) { render() }
        model.icon.observe(this) { showImage(binding.icon, it) }
        model.banner.observe(this) { showImage(binding.banner, it) }
        model.message.observe(this) { message ->
            if (message != null) {
                Toast.makeText(this, LemmyFormModel.describe(this, message), Toast.LENGTH_LONG).show()
                model.message.value = null
            }
        }
        model.created.observe(this) { name ->
            if (name != null) {
                startActivity(Intent(this, ViewSubredditDetailActivity::class.java)
                    .putExtra(ViewSubredditDetailActivity.EXTRA_COMMUNITY_FULL_NAME_KEY, name))
                finish()
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
    }

    override fun onResume() {
        super.onResume()
        if (intent.getStringExtra("owner") != owner()) finish()
    }

    private fun render() {
        val state = model.state.value
        val saved = model.saved
        val loaded = saved != null || (!model.editing && model.languages.isNotEmpty())
        binding.progress.visibility = if (state == LemmyFormModel.State.LOADING || state == LemmyFormModel.State.BUSY)
            View.VISIBLE else View.GONE
        val blocked = model.blockedReason
        binding.status.visibility = if (!loaded || blocked != 0) View.VISIBLE else View.GONE
        binding.status.setText(when {
            blocked != 0 -> blocked
            state == LemmyFormModel.State.ERROR -> R.string.community_editor_load_failed
            else -> R.string.loading
        })
        binding.form.visibility = if (loaded && blocked == 0) View.VISIBLE else View.GONE
        val enabled = state == LemmyFormModel.State.READY
        listOf<View>(binding.icon, binding.banner, binding.name, binding.title, binding.description, binding.nsfw,
            binding.restricted, binding.localOnly, binding.languages, binding.addModerator, binding.transfer, binding.delete)
            .forEach { it.isEnabled = enabled }
        binding.localOnly.visibility = if (model.supportsVisibility) View.VISIBLE else View.GONE
        binding.moderationSection.visibility = if (model.editing) View.VISIBLE else View.GONE
        if (loaded && populated != model.generation) {
            populate(saved ?: CommunityForm())
            populated = model.generation
        }
        if (saved != null) {
            binding.transfer.visibility = if (model.canTransfer() && model.moderators.size > 1) View.VISIBLE else View.GONE
            binding.delete.visibility = if (model.isTopModerator()) View.VISIBLE else View.GONE
            binding.delete.setText(if (saved.deleted) R.string.community_editor_restore else R.string.community_editor_delete)
            renderModerators()
        }
        updateLanguageSummary()
        invalidateOptionsMenu()
    }

    private fun renderModerators() {
        binding.moderators.removeAllViews()
        model.moderators.forEachIndexed { index, moderator ->
            val row = TextView(this).apply {
                text = if (index == 0) getString(R.string.community_editor_top_moderator, moderator.qualifiedName)
                    else moderator.qualifiedName
                minHeight = (48 * resources.displayMetrics.density).toInt()
                gravity = Gravity.CENTER_VERTICAL
                val padding = (16 * resources.displayMetrics.density).toInt()
                setPadding(padding, 0, padding, 0)
                setTextColor(colors.primaryTextColor)
                textSize = 16f
                isEnabled = model.state.value == LemmyFormModel.State.READY
                setBackgroundResource(android.R.drawable.list_selector_background)
                contentDescription = getString(R.string.community_editor_moderator_actions, moderator.qualifiedName)
                setOnClickListener { moderatorActions(moderator) }
            }
            binding.moderators.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun populate(form: CommunityForm) {
        binding.name.setText(form.name)
        binding.title.setText(form.title)
        binding.description.setText(form.description)
        binding.nsfw.isChecked = form.nsfw
        binding.restricted.isChecked = form.postingRestrictedToMods
        binding.localOnly.isChecked = form.localOnly == true
    }

    private fun draft(saved: CommunityForm) = saved.copy(
        name = binding.name.text.toString(),
        title = binding.title.text.toString(),
        description = binding.description.text.toString(),
        icon = model.icon.value ?: saved.icon,
        banner = model.banner.value ?: saved.banner,
        nsfw = binding.nsfw.isChecked,
        postingRestrictedToMods = binding.restricted.isChecked,
        localOnly = if (model.supportsVisibility) binding.localOnly.isChecked else null,
        languages = model.selectedLanguages ?: saved.languages,
    )

    private fun hasChanges(): Boolean {
        if (model.state.value != LemmyFormModel.State.READY) return false
        val saved = model.saved
        return if (saved != null) draft(saved).editForm(saved).isNotEmpty()
            else binding.name.text.isNotBlank() || binding.title.text.isNotBlank() || binding.description.text.isNotBlank()
    }

    private fun save() {
        val saved = model.saved
        if (saved == null) {
            val form = draft(CommunityForm())
            when {
                !CommunityForm.validName(form.name) -> binding.name.error = getString(R.string.community_editor_name_hint)
                form.title.isBlank() -> binding.title.error = getString(R.string.community_editor_title_required)
                else -> model.create(form)
            }
            return
        }
        val changes = draft(saved).editForm(saved)
        if (changes.isEmpty()) {
            Toast.makeText(this, R.string.account_settings_no_changes, Toast.LENGTH_SHORT).show()
        } else if (binding.title.text.isBlank()) {
            binding.title.error = getString(R.string.community_editor_title_required)
        } else {
            model.edit(changes)
        }
    }

    private fun showImage(view: ImageView, url: String?) {
        if (url.isNullOrBlank()) {
            Glide.with(this).clear(view)
            view.setImageDrawable(null)
        } else {
            Glide.with(this).load(url).into(view)
        }
    }

    private fun chooseImage(icon: Boolean) {
        val current = if (icon) model.icon.value else model.banner.value
        val options = mutableListOf(getString(R.string.account_settings_choose_image))
        if (!current.isNullOrBlank()) options.add(getString(R.string.account_settings_remove_image))
        MaterialAlertDialogBuilder(this)
            .setTitle(if (icon) R.string.community_editor_icon else R.string.community_editor_banner)
            .setItems(options.toTypedArray()) { _, which ->
                if (which == 0) {
                    pickingIcon = icon
                    pickImage.launch("image/*")
                } else {
                    (if (icon) model.icon else model.banner).value = ""
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseLanguages() {
        val languages = model.languages
        if (languages.isEmpty()) return
        val selected = (model.selectedLanguages ?: model.saved?.languages ?: emptyList()).toMutableSet()
        val checked = BooleanArray(languages.size) { languages[it].id in selected }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.account_settings_languages)
            .setMultiChoiceItems(languages.map(LemmyLanguage::name).toTypedArray(), checked) { _, which, isChecked ->
                if (isChecked) selected.add(languages[which].id) else selected.remove(languages[which].id)
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                model.selectedLanguages = languages.map(LemmyLanguage::id).filter { it in selected }
                updateLanguageSummary()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun updateLanguageSummary() {
        val ids = model.selectedLanguages ?: model.saved?.languages ?: emptyList()
        val names = model.languages.filter { it.id in ids }.map(LemmyLanguage::name)
        val summary = when {
            ids.isEmpty() || names.size == model.languages.size -> getString(R.string.account_settings_all_languages)
            names.size <= 3 -> names.joinToString(", ")
            else -> resources.getQuantityString(R.plurals.account_settings_language_count, names.size, names.size)
        }
        binding.languages.text = getString(R.string.account_settings_languages_summary, summary)
    }

    private fun moderatorActions(moderator: CommunityModerator) {
        MaterialAlertDialogBuilder(this)
            .setTitle(moderator.qualifiedName)
            .setItems(arrayOf(getString(R.string.community_editor_view_profile),
                getString(R.string.community_editor_remove_moderator))) { _, which ->
                if (which == 0) {
                    startActivity(Intent(this, ViewUserDetailActivity::class.java)
                        .putExtra(ViewUserDetailActivity.EXTRA_USER_NAME_KEY, moderator.name)
                        .putExtra(ViewUserDetailActivity.EXTRA_QUALIFIED_USER_NAME_KEY, moderator.qualifiedName))
                } else {
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.community_editor_remove_moderator)
                        .setMessage(getString(R.string.community_editor_remove_moderator_message, moderator.qualifiedName))
                        .setPositiveButton(R.string.community_editor_remove) { _, _ -> model.setModerator(moderator.id, false) }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            }
            .show()
    }

    private fun field(hint: Int): EditText = EditText(this).apply {
        setHint(hint)
        isSingleLine = true
        setTextColor(colors.primaryTextColor)
        setHintTextColor(colors.secondaryTextColor)
    }

    private fun form(vararg views: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = (20 * resources.displayMetrics.density).toInt()
        setPadding(padding, padding / 2, padding, 0)
        views.forEach(::addView)
    }

    private fun addModerator() {
        val name = field(R.string.community_editor_user_hint)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.community_editor_add_moderator)
            .setView(form(name))
            .setPositiveButton(R.string.community_editor_add) { _, _ ->
                val user = name.text.toString().trim().removePrefix("@")
                if (user.isNotEmpty()) model.addModerator(user)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun transfer() {
        val candidates = model.moderators.drop(1)
        if (candidates.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.community_editor_transfer)
            .setItems(candidates.map(CommunityModerator::qualifiedName).toTypedArray()) { _, which ->
                val target = candidates[which]
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.community_editor_transfer)
                    .setMessage(getString(R.string.community_editor_transfer_message, target.qualifiedName))
                    .setPositiveButton(R.string.community_editor_transfer) { _, _ -> model.transfer(target.id) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun delete() {
        val saved = model.saved ?: return
        val restore = saved.deleted
        MaterialAlertDialogBuilder(this)
            .setTitle(if (restore) R.string.community_editor_restore else R.string.community_editor_delete)
            .setMessage(if (restore) R.string.community_editor_restore_message else R.string.community_editor_delete_message)
            .setPositiveButton(if (restore) R.string.community_editor_restore else R.string.delete) { _, _ ->
                model.delete(!restore)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun leave() {
        if (hasChanges()) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.account_settings_discard)
                .setPositiveButton(R.string.discard) { _, _ -> finish() }
                .setNegativeButton(R.string.no, null)
                .show()
        } else {
            finish()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.account_settings_activity, menu)
        applyMenuItemTheme(menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_save_account_settings)?.isVisible = model.blockedReason == 0
        menu.findItem(R.id.action_save_account_settings)?.isEnabled = model.state.value == LemmyFormModel.State.READY
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> leave()
            R.id.action_save_account_settings -> save()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("owner", intent.getStringExtra("owner"))
        outState.putInt("populated", populated)
        outState.putBoolean("picking_icon", pickingIcon)
    }

    override fun getDefaultSharedPreferences() = prefs
    override fun getCustomThemeWrapper() = colors
    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(colors.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        val primary = colors.primaryTextColor
        val secondary = colors.secondaryTextColor
        binding.status.setTextColor(primary)
        binding.moderatorsHeader.setTextColor(colors.colorAccent)
        ViewCompat.setAccessibilityHeading(binding.moderatorsHeader, true)
        listOf(binding.imageHint, binding.nameHint).forEach { it.setTextColor(secondary) }
        listOf(binding.name, binding.title, binding.description).forEach {
            it.setTextColor(primary)
            it.setHintTextColor(secondary)
        }
        listOf(binding.nsfw, binding.restricted, binding.localOnly, binding.languages, binding.addModerator,
            binding.transfer).forEach { it.setTextColor(primary) }
        binding.delete.setTextColor(colors.downvoted)
        if (typeface != null) Utils.setFontToAllTextViews(binding.root, typeface)
    }
}

class CommunityEditorModel : LemmyFormModel() {
    val icon = MutableLiveData<String?>()
    val banner = MutableLiveData<String?>()
    val created = MutableLiveData<String?>()
    var saved: CommunityForm? = null
        private set
    var moderators: List<CommunityModerator> = emptyList()
        private set
    var languages: List<LemmyLanguage> = emptyList()
        private set
    var selectedLanguages: List<Int>? = null
    var generation = 0
        private set
    var supportsVisibility = false
        private set
    /** A message explaining why the signed-in user cannot use this screen, or 0. */
    var blockedReason = 0
        private set
    var editing = false
        private set
    private var me = 0
    private var admin = false
    private var communityId = 0
    private lateinit var retrofit: Retrofit
    private lateinit var jwt: String
    private lateinit var api: CommunityManagementAPI

    fun start(client: Retrofit, token: String, community: Int) {
        if (::api.isInitialized) return
        retrofit = client
        jwt = token
        communityId = community
        editing = community > 0
        api = client.create(CommunityManagementAPI::class.java)
        load()
    }

    fun load() {
        state.value = State.LOADING
        api.site().enqueue(callback({ state.value = State.ERROR }) { body ->
            val site = JSONObject(body)
            languages = LemmyAccountSettings.languages(site)
            val user = site.optJSONObject("my_user")?.getJSONObject("local_user_view")
            me = user?.getJSONObject("person")?.getInt("id") ?: 0
            admin = user?.getJSONObject("local_user")?.optBoolean("admin") == true ||
                user?.getJSONObject("person")?.optBoolean("admin") == true
            supportsVisibility = versionAtLeast(site.optString("version"), 0, 19, 4)
            if (!editing) {
                val adminsOnly = site.optJSONObject("site_view")?.optJSONObject("local_site")
                    ?.optBoolean("community_creation_admin_only") == true
                blockedReason = if (adminsOnly && !admin) R.string.community_editor_admins_only else 0
                generation++
                state.value = State.READY
            } else {
                loadCommunity()
            }
        })
    }

    private fun loadCommunity(after: () -> Unit = {}) {
        api.community(communityId).enqueue(callback({ state.value = if (saved == null) State.ERROR else State.READY }) { body ->
            val response = JSONObject(body)
            val form = CommunityForm.parse(response)
            moderators = CommunityForm.moderators(response)
            supportsVisibility = supportsVisibility || form.localOnly != null
            blockedReason = if (admin || moderators.any { it.id == me }) 0 else R.string.community_editor_not_moderator
            saved = form
            selectedLanguages = null
            icon.value = form.icon
            banner.value = form.banner
            generation++
            state.value = State.READY
            after()
        })
    }

    fun isTopModerator() = moderators.firstOrNull()?.id == me
    fun canTransfer() = admin || isTopModerator()

    fun upload(uri: Uri, isIcon: Boolean, resolver: ContentResolver, executor: Executor) {
        if (!ready()) return
        executor.execute {
            val result = runCatching { LemmyMediaUploader.upload(retrofit, jwt, resolver, uri, false) }
            main.post {
                result.onSuccess { url -> (if (isIcon) icon else banner).value = url }
                    .onFailure { message.value = Message(detail = it.message) }
                state.value = State.READY
            }
        }
    }

    fun create(form: CommunityForm) {
        if (!ready()) return
        api.create(form.createForm() + ("auth" to jwt)).enqueue(callback { body ->
            val community = JSONObject(body).getJSONObject("community_view").getJSONObject("community")
            state.value = State.READY
            created.value = LemmyUtils.actorID2FullName(community.getString("actor_id"))
        })
    }

    fun edit(changes: Map<String, Any>) {
        if (!ready()) return
        api.edit(changes + ("auth" to jwt)).enqueue(callback { _ ->
            message.value = Message(R.string.community_editor_saved)
            loadCommunity()
        })
    }

    fun setModerator(person: Int, added: Boolean) {
        if (!ready()) return
        api.moderator(mapOf("community_id" to communityId, "person_id" to person, "added" to added, "auth" to jwt))
            .enqueue(callback { _ -> loadCommunity() })
    }

    fun addModerator(user: String) {
        if (!ready()) return
        api.person(user, 1).enqueue(callback { body ->
            val person = JSONObject(body).getJSONObject("person_view").getJSONObject("person").getInt("id")
            api.moderator(mapOf("community_id" to communityId, "person_id" to person, "added" to true, "auth" to jwt))
                .enqueue(callback { _ ->
                    message.value = Message(R.string.community_editor_moderator_added)
                    loadCommunity()
                })
        })
    }

    fun transfer(person: Int) {
        if (!ready()) return
        api.transfer(mapOf("community_id" to communityId, "person_id" to person, "auth" to jwt))
            .enqueue(callback { _ -> loadCommunity() })
    }

    fun delete(deleted: Boolean) {
        if (!ready()) return
        api.delete(mapOf("community_id" to communityId, "deleted" to deleted, "auth" to jwt)).enqueue(callback { _ ->
            message.value = Message(if (deleted) R.string.community_editor_deleted else R.string.community_editor_restored)
            loadCommunity()
        })
    }

    private fun versionAtLeast(version: String, major: Int, minor: Int, patch: Int): Boolean {
        val parts = version.removePrefix("v").split('.', '-').mapNotNull(String::toIntOrNull)
        if (parts.size < 3) return false
        return compareValuesBy(parts, listOf(major, minor, patch), { it[0] }, { it[1] }, { it[2] }) >= 0
    }
}
