package eu.toldi.infinityforlemmy.activities

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.account.AccountSettingsAPI
import eu.toldi.infinityforlemmy.account.LemmyAccountSettings
import eu.toldi.infinityforlemmy.account.LemmyLanguage
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.asynctasks.SwitchToAnonymousMode
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityAccountSettingsBinding
import eu.toldi.infinityforlemmy.utils.LemmyFormModel
import eu.toldi.infinityforlemmy.utils.LemmyMediaUploader
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import retrofit2.Retrofit
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named

/** Edits the signed-in user's Lemmy profile and account settings on their own instance. */
class AccountSettingsActivity : BaseActivity() {
    @Inject @field:Named("no_oauth") lateinit var holder: RetrofitHolder
    @Inject @field:Named("current_account") lateinit var account: SharedPreferences
    @Inject @field:Named("default") lateinit var prefs: SharedPreferences
    @Inject lateinit var colors: CustomThemeWrapper
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var executor: Executor
    private lateinit var binding: ActivityAccountSettingsBinding
    private lateinit var model: AccountSettingsModel
    private var populated = -1
    private var pickingAvatar = true

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.upload(uri, pickingAvatar, contentResolver, executor)
    }
    private val exportTo = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) model.exportSettings(uri, contentResolver, executor)
    }
    private val importFrom = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmImport(uri)
    }

    private fun owner(): String = account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null).orEmpty() +
            "|" + account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        binding = ActivityAccountSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.account_settings)
        applyCustomTheme()

        val token = account.getString(SharedPreferencesUtils.ACCESS_TOKEN, null)
        val instance = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null)
        if (token.isNullOrEmpty() || instance.isNullOrEmpty()) {
            Toast.makeText(this, R.string.login_first, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val owner = owner()
        if (savedInstanceState != null && savedInstanceState.getString("owner") != owner) {
            finish()
            return
        }
        intent.putExtra("owner", owner)
        populated = savedInstanceState?.getInt("populated", -1) ?: -1
        pickingAvatar = savedInstanceState?.getBoolean("picking_avatar", true) ?: true

        model = ViewModelProvider(this)[AccountSettingsModel::class.java]
        model.start(holder.forAccount(instance, token), token)

        binding.sortType.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            resources.getStringArray(R.array.account_settings_sort_labels))
        binding.listingType.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            resources.getStringArray(R.array.account_settings_listing_labels))
        binding.status.setOnClickListener { if (model.state.value == LemmyFormModel.State.ERROR) model.load() }
        binding.avatar.setOnClickListener { chooseImage(true) }
        binding.banner.setOnClickListener { chooseImage(false) }
        binding.languages.setOnClickListener { chooseLanguages() }
        binding.changePassword.setOnClickListener { changePassword() }
        binding.twoFactor.setOnClickListener { twoFactor() }
        binding.exportSettings.setOnClickListener {
            exportTo.launch(account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, "lemmy")!!
                .replace('@', '_') + "-settings.json")
        }
        binding.importSettings.setOnClickListener { importFrom.launch(arrayOf("application/json", "text/plain", "*/*")) }
        binding.deleteAccount.setOnClickListener { deleteAccount() }
        binding.uploadedMedia.setOnClickListener { startActivity(Intent(this, UploadedMediaActivity::class.java)) }

        model.state.observe(this) { state -> render(state) }
        model.avatar.observe(this) { url -> showImage(binding.avatar, url) }
        model.banner.observe(this) { url -> showImage(binding.banner, url) }
        model.message.observe(this) { message ->
            if (message != null) {
                Toast.makeText(this, LemmyFormModel.describe(this, message), Toast.LENGTH_LONG).show()
                model.message.value = null
            }
        }
        model.token.observe(this) { jwt -> if (jwt != null) storeToken(jwt) }
        model.deleted.observe(this) { deleted -> if (deleted == true) signOut() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
    }

    override fun onResume() {
        super.onResume()
        if (intent.getStringExtra("owner") != owner()) finish()
    }

    private fun render(state: LemmyFormModel.State) {
        val saved = model.saved
        binding.progress.visibility = if (state == LemmyFormModel.State.LOADING ||
            state == LemmyFormModel.State.BUSY) View.VISIBLE else View.GONE
        binding.status.visibility = if (saved == null) View.VISIBLE else View.GONE
        binding.status.setText(if (state == LemmyFormModel.State.ERROR) R.string.account_settings_load_failed
            else R.string.loading)
        binding.form.visibility = if (saved == null) View.GONE else View.VISIBLE
        setFormEnabled(state == LemmyFormModel.State.READY)
        if (saved != null && populated != model.generation) {
            populate(saved)
            populated = model.generation
        }
        if (saved != null) {
            binding.twoFactor.setText(if (saved.totpEnabled) R.string.account_settings_disable_2fa
                else R.string.account_settings_enable_2fa)
            binding.emailStatus.text = when {
                saved.email.isBlank() -> getString(R.string.account_settings_email_hint)
                saved.emailVerified -> getString(R.string.account_settings_email_verified)
                else -> getString(R.string.account_settings_email_unverified)
            }
            updateLanguageSummary()
        }
        invalidateOptionsMenu()
    }

    private fun setFormEnabled(enabled: Boolean) {
        listOf<View>(binding.avatar, binding.banner, binding.displayName, binding.bio, binding.matrix, binding.email,
            binding.botAccount, binding.showNsfw, binding.blurNsfw, binding.showBotAccounts, binding.showReadPosts,
            binding.showScores, binding.showAvatars, binding.languages, binding.sortType, binding.listingType,
            binding.emailNotifications, binding.changePassword, binding.twoFactor, binding.uploadedMedia, binding.exportSettings,
            binding.importSettings, binding.deleteAccount).forEach { it.isEnabled = enabled }
    }

    private fun populate(settings: LemmyAccountSettings) {
        binding.displayName.setText(settings.displayName)
        binding.bio.setText(settings.bio)
        binding.matrix.setText(settings.matrixUserId)
        binding.email.setText(settings.email)
        binding.botAccount.isChecked = settings.botAccount
        binding.showNsfw.isChecked = settings.showNsfw
        binding.blurNsfw.isChecked = settings.blurNsfw
        binding.showBotAccounts.isChecked = settings.showBotAccounts
        binding.showReadPosts.isChecked = settings.showReadPosts
        binding.showScores.isChecked = settings.showScores
        binding.showAvatars.isChecked = settings.showAvatars
        binding.emailNotifications.isChecked = settings.sendNotificationsToEmail
        binding.sortType.setSelection(LemmyAccountSettings.SORT_TYPES.indexOf(settings.defaultSortType).coerceAtLeast(0))
        binding.listingType.setSelection(LemmyAccountSettings.LISTING_TYPES.indexOf(settings.defaultListingType).coerceAtLeast(0))
    }

    private fun draft(saved: LemmyAccountSettings) = saved.copy(
        displayName = binding.displayName.text.toString(),
        bio = binding.bio.text.toString(),
        avatar = model.avatar.value ?: saved.avatar,
        banner = model.banner.value ?: saved.banner,
        matrixUserId = binding.matrix.text.toString(),
        email = binding.email.text.toString(),
        botAccount = binding.botAccount.isChecked,
        showNsfw = binding.showNsfw.isChecked,
        blurNsfw = binding.blurNsfw.isChecked,
        showBotAccounts = binding.showBotAccounts.isChecked,
        showReadPosts = binding.showReadPosts.isChecked,
        showScores = binding.showScores.isChecked,
        showAvatars = binding.showAvatars.isChecked,
        sendNotificationsToEmail = binding.emailNotifications.isChecked,
        defaultSortType = LemmyAccountSettings.SORT_TYPES.getOrElse(binding.sortType.selectedItemPosition) { saved.defaultSortType },
        defaultListingType = LemmyAccountSettings.LISTING_TYPES.getOrElse(binding.listingType.selectedItemPosition) { saved.defaultListingType },
        discussionLanguages = model.selectedLanguages ?: saved.discussionLanguages,
    )

    private fun changes(): Map<String, Any> {
        val saved = model.saved ?: return emptyMap()
        return draft(saved).changesFrom(saved)
    }

    private fun showImage(view: android.widget.ImageView, url: String?) {
        if (url.isNullOrBlank()) {
            Glide.with(this).clear(view)
            view.setImageDrawable(null)
        } else {
            Glide.with(this).load(url).into(view)
        }
    }

    private fun chooseImage(avatar: Boolean) {
        val current = if (avatar) model.avatar.value else model.banner.value
        val options = mutableListOf(getString(R.string.account_settings_choose_image))
        if (!current.isNullOrBlank()) options.add(getString(R.string.account_settings_remove_image))
        MaterialAlertDialogBuilder(this)
            .setTitle(if (avatar) R.string.account_settings_avatar else R.string.account_settings_banner)
            .setItems(options.toTypedArray()) { _, which ->
                if (which == 0) {
                    pickingAvatar = avatar
                    pickImage.launch("image/*")
                } else if (avatar) {
                    model.avatar.value = ""
                } else {
                    model.banner.value = ""
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseLanguages() {
        val languages = model.languages
        if (languages.isEmpty()) return
        val selected = (model.selectedLanguages ?: model.saved?.discussionLanguages ?: emptyList()).toMutableSet()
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
        val ids = model.selectedLanguages ?: model.saved?.discussionLanguages ?: emptyList()
        val names = model.languages.filter { it.id in ids }.map(LemmyLanguage::name)
        val summary = when {
            ids.isEmpty() || names.size == model.languages.size -> getString(R.string.account_settings_all_languages)
            names.size <= 3 -> names.joinToString(", ")
            else -> resources.getQuantityString(R.plurals.account_settings_language_count, names.size, names.size)
        }
        binding.languages.text = getString(R.string.account_settings_languages_summary, summary)
    }

    private fun passwordField(hint: Int): EditText = EditText(this).apply {
        setHint(hint)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        setTextColor(colors.primaryTextColor)
        setHintTextColor(colors.secondaryTextColor)
    }

    private fun form(vararg views: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = (20 * resources.displayMetrics.density).toInt()
        setPadding(padding, padding / 2, padding, 0)
        views.forEach(::addView)
    }

    private fun changePassword() {
        val old = passwordField(R.string.account_settings_current_password)
        val new = passwordField(R.string.account_settings_new_password)
        val verify = passwordField(R.string.account_settings_verify_password)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.account_settings_change_password)
            .setView(form(old, new, verify))
            .setPositiveButton(R.string.account_settings_change_password, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            when {
                new.text.length < 10 -> new.error = getString(R.string.account_settings_password_length)
                new.text.toString() != verify.text.toString() -> verify.error = getString(R.string.account_settings_password_mismatch)
                else -> {
                    model.changePassword(old.text.toString(), new.text.toString())
                    dialog.dismiss()
                }
            }
        }
    }

    private fun twoFactor() {
        val saved = model.saved ?: return
        if (saved.totpEnabled) {
            askTotpCode(R.string.account_settings_disable_2fa, false)
            return
        }
        model.generateTotp { url ->
            val link = TextView(this).apply {
                text = getString(R.string.account_settings_2fa_secret, url)
                setTextIsSelectable(true)
                setTextColor(colors.primaryTextColor)
            }
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.account_settings_enable_2fa)
                .setView(form(link))
                .setPositiveButton(R.string.account_settings_2fa_next) { _, _ ->
                    askTotpCode(R.string.account_settings_enable_2fa, true)
                }
                .setNeutralButton(R.string.account_settings_2fa_open) { _, _ ->
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (e: ActivityNotFoundException) {
                        copy(url)
                    }
                    Handler(Looper.getMainLooper()).postDelayed({
                        if (!isFinishing) askTotpCode(R.string.account_settings_enable_2fa, true)
                    }, 500)
                }
                .setNegativeButton(R.string.copy_text) { _, _ ->
                    copy(url)
                    askTotpCode(R.string.account_settings_enable_2fa, true)
                }
                .show()
        }
    }

    private fun askTotpCode(title: Int, enable: Boolean) {
        val code = EditText(this).apply {
            setHint(R.string.account_settings_2fa_code)
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(colors.primaryTextColor)
            setHintTextColor(colors.secondaryTextColor)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(if (enable) R.string.account_settings_2fa_enable_message else R.string.account_settings_2fa_disable_message)
            .setView(form(code))
            .setPositiveButton(title) { _, _ -> model.updateTotp(code.text.toString().trim(), enable) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun copy(text: String) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText(getString(R.string.account_settings_2fa_code), text))
        Toast.makeText(this, R.string.copy_success, Toast.LENGTH_SHORT).show()
    }

    private fun confirmImport(uri: Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.account_settings_import)
            .setMessage(R.string.account_settings_import_message)
            .setPositiveButton(R.string.account_settings_import) { _, _ -> model.importSettings(uri, contentResolver, executor) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun deleteAccount() {
        val password = passwordField(R.string.account_settings_current_password)
        val content = CheckBox(this).apply {
            setText(R.string.account_settings_delete_content)
            setTextColor(colors.primaryTextColor)
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.account_settings_delete)
            .setMessage(getString(R.string.account_settings_delete_message,
                account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, "")))
            .setView(form(password, content))
            .setPositiveButton(R.string.delete, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (password.text.isEmpty()) {
                password.error = getString(R.string.account_settings_password_required)
            } else {
                model.deleteAccount(password.text.toString(), content.isChecked)
                dialog.dismiss()
            }
        }
    }

    private fun storeToken(jwt: String) {
        model.token.value = null
        val name = account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null) ?: return
        val instance = account.getString(SharedPreferencesUtils.ACCOUNT_INSTANCE, null) ?: return
        val bearer = account.getBoolean(SharedPreferencesUtils.instanceBearerAuthKey(instance),
            account.getBoolean(SharedPreferencesUtils.BEARER_TOKEN_AUTH, true))
        account.edit().putString(SharedPreferencesUtils.ACCESS_TOKEN, jwt).apply()
        holder.setAccount(instance, if (bearer) jwt else null)
        intent.putExtra("owner", owner())
        model.start(holder.forAccount(instance, jwt), jwt, restart = true)
        executor.execute { database.accountDao().updateAccessTokenAndRefreshToken(name, jwt) }
    }

    private fun signOut() {
        SwitchToAnonymousMode.switchToAnonymousMode(database, account, executor, Handler(Looper.getMainLooper()), true) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
    }

    private fun save() {
        val saved = model.saved ?: return
        val changes = draft(saved).changesFrom(saved)
        if (changes.isEmpty()) {
            Toast.makeText(this, R.string.account_settings_no_changes, Toast.LENGTH_SHORT).show()
            return
        }
        val name = account.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        model.save(changes) { updated ->
            if (name == null) return@save
            val displayName = updated.displayName.ifBlank { updated.name.ifBlank { name.substringBefore('@') } }
            account.edit().putString(SharedPreferencesUtils.ACCOUNT_NAME, displayName)
                .putString(SharedPreferencesUtils.ACCOUNT_IMAGE_URL, updated.avatar).apply()
            executor.execute { database.accountDao().updateProfile(name, displayName, updated.avatar, updated.banner) }
        }
    }

    private fun leave() {
        if (model.state.value == LemmyFormModel.State.READY && changes().isNotEmpty()) {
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
        outState.putBoolean("picking_avatar", pickingAvatar)
    }

    override fun getDefaultSharedPreferences() = prefs
    override fun getCustomThemeWrapper() = colors
    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(colors.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        val primary = colors.primaryTextColor
        val secondary = colors.secondaryTextColor
        binding.status.setTextColor(primary)
        listOf(binding.profileHeader, binding.contentHeader, binding.defaultsHeader, binding.notificationsHeader,
            binding.securityHeader, binding.dataHeader).forEach {
            it.setTextColor(colors.colorAccent)
            androidx.core.view.ViewCompat.setAccessibilityHeading(it, true)
        }
        listOf(binding.imageHint, binding.emailStatus, binding.contentHint, binding.defaultsHint, binding.sortLabel,
            binding.listingLabel).forEach { it.setTextColor(secondary) }
        listOf(binding.displayName, binding.bio, binding.matrix, binding.email).forEach {
            it.setTextColor(primary)
            it.setHintTextColor(secondary)
        }
        listOf(binding.languages, binding.changePassword, binding.twoFactor, binding.uploadedMedia, binding.exportSettings,
            binding.importSettings).forEach { it.setTextColor(primary) }
        binding.deleteAccount.setTextColor(colors.downvoted)
        listOf<SwitchMaterial>(binding.botAccount, binding.showNsfw, binding.blurNsfw, binding.showBotAccounts,
            binding.showReadPosts, binding.showScores, binding.showAvatars, binding.emailNotifications)
            .forEach { it.setTextColor(primary) }
        if (typeface != null) eu.toldi.infinityforlemmy.utils.Utils.setFontToAllTextViews(binding.root, typeface)
    }
}

class AccountSettingsModel : LemmyFormModel() {
    val avatar = MutableLiveData<String?>()
    val banner = MutableLiveData<String?>()
    val token = MutableLiveData<String?>()
    val deleted = MutableLiveData(false)
    var saved: LemmyAccountSettings? = null
        private set
    var languages: List<LemmyLanguage> = emptyList()
        private set
    var selectedLanguages: List<Int>? = null
    /** Increases each time fresh settings arrive from the instance, so the form is filled once per load. */
    var generation = 0
        private set
    private lateinit var retrofit: Retrofit
    private lateinit var jwt: String
    private lateinit var lemmy: LemmyAPI
    private lateinit var api: AccountSettingsAPI

    fun start(client: Retrofit, accessToken: String, restart: Boolean = false) {
        if (::api.isInitialized && !restart) return
        retrofit = client
        jwt = accessToken
        lemmy = client.create(LemmyAPI::class.java)
        api = client.create(AccountSettingsAPI::class.java)
        if (!restart) load()
    }

    fun load() {
        state.value = State.LOADING
        lemmy.getSiteInfo(null).enqueue(callback({ state.value = if (saved == null) State.ERROR else State.READY }) { body ->
            val site = JSONObject(body)
            val settings = LemmyAccountSettings.parse(site) ?: error("The instance did not return a signed-in user.")
            languages = LemmyAccountSettings.languages(site)
            saved = settings
            selectedLanguages = null
            avatar.value = settings.avatar
            banner.value = settings.banner
            generation++
            state.value = State.READY
        })
    }

    fun save(changes: Map<String, Any>, stored: (LemmyAccountSettings) -> Unit) {
        val before = saved ?: return
        if (!ready()) return
        api.save(changes + ("auth" to jwt)).enqueue(callback { _ ->
            stored(before.copy(
                displayName = (changes["display_name"] as? String) ?: before.displayName,
                avatar = (changes["avatar"] as? String) ?: before.avatar,
                banner = (changes["banner"] as? String) ?: before.banner))
            message.value = Message(R.string.account_settings_saved)
            load()
        })
    }

    fun upload(uri: Uri, isAvatar: Boolean, resolver: android.content.ContentResolver, executor: Executor) {
        if (!ready()) return
        executor.execute {
            val result = runCatching { LemmyMediaUploader.upload(retrofit, jwt, resolver, uri, false) }
            main.post {
                result.onSuccess { url -> (if (isAvatar) avatar else banner).value = url }
                    .onFailure { message.value = Message(detail = it.message) }
                state.value = State.READY
            }
        }
    }

    fun changePassword(old: String, new: String) {
        if (!ready()) return
        api.changePassword(mapOf("old_password" to old, "new_password" to new, "new_password_verify" to new, "auth" to jwt))
            .enqueue(callback { body ->
                val newToken = JSONObject(body).optString("jwt")
                if (newToken.isNotBlank()) {
                    jwt = newToken
                    token.value = newToken
                }
                message.value = Message(R.string.account_settings_password_changed)
                state.value = State.READY
            })
    }

    fun generateTotp(show: (String) -> Unit) {
        if (!ready()) return
        api.generateTotp(mapOf("auth" to jwt)).enqueue(callback { body ->
            state.value = State.READY
            show(JSONObject(body).getString("totp_secret_url"))
        })
    }

    fun updateTotp(code: String, enabled: Boolean) {
        if (!ready()) return
        api.updateTotp(mapOf("totp_token" to code, "enabled" to enabled, "auth" to jwt)).enqueue(callback { _ ->
            message.value = Message(if (enabled) R.string.account_settings_2fa_enabled else R.string.account_settings_2fa_disabled)
            load()
        })
    }

    fun exportSettings(uri: Uri, resolver: android.content.ContentResolver, executor: Executor) {
        if (!ready()) return
        api.exportSettings().enqueue(callback { body ->
            executor.execute {
                val written = runCatching {
                    resolver.openOutputStream(uri, "wt")!!.use { it.write(body.toByteArray()) }
                }
                main.post {
                    message.value = if (written.isSuccess) Message(R.string.account_settings_exported)
                        else Message(detail = written.exceptionOrNull()?.message)
                    state.value = State.READY
                }
            }
        })
    }

    fun importSettings(uri: Uri, resolver: android.content.ContentResolver, executor: Executor) {
        if (!ready()) return
        executor.execute {
            val text = runCatching {
                resolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }.also { JSONObject(it) }
            }
            main.post {
                text.onSuccess { json ->
                    api.importSettings(json.toRequestBody("application/json".toMediaType())).enqueue(callback { _ ->
                        message.value = Message(R.string.account_settings_imported)
                        load()
                    })
                }.onFailure {
                    message.value = Message(R.string.account_settings_invalid_file)
                    state.value = State.READY
                }
            }
        }
    }

    fun deleteAccount(password: String, deleteContent: Boolean) {
        if (!ready()) return
        api.deleteAccount(mapOf("password" to password, "delete_content" to deleteContent, "auth" to jwt))
            .enqueue(callback { _ -> deleted.value = true })
    }
}
