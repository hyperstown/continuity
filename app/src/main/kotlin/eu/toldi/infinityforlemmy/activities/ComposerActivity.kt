package eu.toldi.infinityforlemmy.activities

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RedditDataRoomDatabase
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.account.Account
import eu.toldi.infinityforlemmy.account.LemmyLanguage
import eu.toldi.infinityforlemmy.bottomsheetfragments.AccountChooserBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.MediaSourceBottomSheetFragment
import eu.toldi.infinityforlemmy.composer.ComposerModel
import eu.toldi.infinityforlemmy.composer.Drafts
import eu.toldi.infinityforlemmy.composer.FormattingBar
import eu.toldi.infinityforlemmy.composer.MarkdownEdits
import eu.toldi.infinityforlemmy.composer.Mention
import eu.toldi.infinityforlemmy.composer.NameSearch
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityComposerBinding
import eu.toldi.infinityforlemmy.databinding.ItemNameSuggestionBinding
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named

/** A screen that writes something for Lemmy: with a choice of the account, Markdown, pictures, and a draft of what is not sent yet. */
abstract class ComposerActivity : BaseActivity(), AccountChooserBottomSheetFragment.AccountChooserListener,
    MediaSourceBottomSheetFragment.Listener {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject @field:Named("nsfw_and_spoiler") lateinit var nsfwSettings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var database: RedditDataRoomDatabase
    @Inject lateinit var executor: Executor
    @Inject @field:Named("no_oauth") lateinit var clients: RetrofitHolder

    protected lateinit var page: ActivityComposerBinding
    private lateinit var formatting: FormattingBar
    private lateinit var peopleSearch: NameSearch<*>
    private lateinit var communitySearch: NameSearch<*>
    /** Where the camera writes to. */
    private var cameraFile: Uri? = null
    private var purpose = ComposerModel.Purpose.TEXT

    /** The content as it was before anything was written; what is like this needs no draft. */
    private var original = ""
    /** The content of the draft, as far as this screen has written or shown it. */
    private var draft = ""
    /** Whether there is another draft in its place, which was not shown because the screen had something to begin with. */
    private var isPlaceTaken = false

    private val pickMedia = registerForActivityResult(PickMedia()) { files -> addFiles(files) }
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture(), ::onCameraClosed)
    private val recordVideo = registerForActivityResult(ActivityResultContracts.CaptureVideo(), ::onCameraClosed)
    private val preview = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            submit()
        }
    }

    protected abstract val model: ComposerModel

    /** What this is written for, such as "comment:5" for a reply to that comment. */
    protected abstract val draftTarget: String

    /** One of the types in [Drafts]. */
    protected abstract val draftType: String

    /** Where the draft is kept. */
    private lateinit var draftKey: String

    /** The address of the instance that the app showed when this was opened: it gave the numbers of posts and comments. */
    protected lateinit var origin: String
        private set

    /** Calls Dagger. */
    protected abstract fun inject()

    /** Fills [above] and [below], the places over and under the row with the account. */
    protected abstract fun onCreateContent(above: ViewGroup, below: ViewGroup, savedInstanceState: Bundle?)

    /** Everything that was entered, in a form that [showContent] understands. */
    protected abstract fun readContent(): String

    protected abstract fun showContent(content: String)

    /** Whether there is nothing that a draft would have to keep. */
    protected abstract fun isEmpty(content: String): Boolean

    /** What keeps this from being sent, or null. */
    protected abstract fun findProblem(): Int?

    /**
     * Sends what was entered.
     *
     * @param draft the key of the draft that is not needed any more after that, or null without one
     */
    protected abstract fun send(draft: String?)

    /** The instance has it now. */
    protected abstract fun onSent()

    /** Puts an uploaded file to its place that is not for the text. */
    protected open fun onUploaded(upload: ComposerModel.Upload) = Unit

    protected open fun onAuthorChanged(author: Account) = Unit

    /**
     * The number of the language that the author chose. With null, the instance chooses for something new, and a change keeps the
     * language.
     */
    protected open var language: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        inject()
        setImmersiveModeNotApplicableBelowAndroid16()
        super.onCreate(savedInstanceState)
        page = ActivityComposerBinding.inflate(layoutInflater)
        setContentView(page.root)
        applyEdgeToEdgeInsets(page.root, page.toolbar, true)
        setSupportActionBar(page.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        model.clients = clients
        origin = savedInstanceState?.getString(ORIGIN_STATE) ?: clients.baseURL
        draftKey = savedInstanceState?.getString(DRAFT_KEY_STATE)
            ?: Drafts.key(currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null), origin, draftType, draftTarget)
        cameraFile = savedInstanceState?.getParcelable(CAMERA_FILE_STATE)
        purpose = ComposerModel.Purpose.values()[savedInstanceState?.getInt(PURPOSE_STATE) ?: 0]

        formatting = FormattingBar(page.text, page.formatting, theme.primaryIconColor) { chooseFile(ComposerModel.Purpose.TEXT) }
        listenToMentions()
        onCreateContent(page.above, page.below, savedInstanceState)
        if (savedInstanceState != null) {
            language = savedInstanceState.getInt(LANGUAGE_STATE, NO_LANGUAGE).takeIf { it != NO_LANGUAGE }
        }
        applyCustomTheme()

        original = savedInstanceState?.getString(ORIGINAL_STATE) ?: readContent()
        draft = savedInstanceState?.getString(DRAFT_STATE).orEmpty()
        isPlaceTaken = savedInstanceState?.getBoolean(PLACE_TAKEN_STATE) == true
        listenToAuthor()
        if (savedInstanceState != null) findAuthor(savedInstanceState.getString(AUTHOR_STATE))
        else findAuthor(restoreDraft()?.takeIf(String::isNotEmpty))
        listenToUploads()
        model.languages.observe(this) { languages ->
            invalidateOptionsMenu()
            if (languages.isNotEmpty() && model.isLanguageWanted) {
                chooseLanguage()
            }
        }
        model.isSending.observe(this) { isSending ->
            page.progress.isVisible = isSending
            invalidateOptionsMenu()
        }
        model.message.observe(this) { text ->
            if (text != null) {
                model.message.value = null
                say(text)
            }
        }
        model.isSent.observe(this) { isSent ->
            if (isSent) {
                onSent()
                finish()
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
    }

    protected fun say(text: String, @StringRes action: Int = 0, onAction: () -> Unit = {}) {
        val bar = Snackbar.make(page.root, text, Snackbar.LENGTH_LONG).setAnchorView(page.bars)
        // It stays above them when the keyboard opens or a file is on its way.
        bar.isAnchorViewLayoutListenerEnabled = true
        if (action != 0) {
            bar.setAction(action) { onAction() }
        }
        applySnackBarTheme(bar)
        bar.show()
    }

    // Who writes

    private fun listenToAuthor() {
        model.author.observe(this) { author ->
            if (author != null) {
                page.authorName.text = author.accountName
                Utils.showIcon(page.authorIcon, author.profileImageUrl)
                onAuthorChanged(author)
            }
        }
        page.author.setOnClickListener { AccountChooserBottomSheetFragment().show(supportFragmentManager, null) }
    }

    /** @param name of the account to begin with, or null for the current one */
    private fun findAuthor(name: String?) {
        if (model.author.value != null) {
            return
        }
        executor.execute {
            val accounts = database.accountDao()
            val author = name?.let(accounts::getAccountData) ?: accounts.currentAccount
            val others = if (author == null) accounts.allAccounts else emptyList()
            runOnUiThread {
                if (author != null) {
                    model.author.value = author
                } else if (others.isEmpty()) {
                    Toast.makeText(this, R.string.login_first, Toast.LENGTH_SHORT).show()
                    finish()
                } else if (!supportFragmentManager.isStateSaved) {
                    // Signed out: one of the accounts can still write this.
                    page.author.callOnClick()
                }
            }
        }
    }

    override fun onAccountSelected(account: Account) {
        if (account.instance_url.trimEnd('/') != (model.author.value?.instance_url ?: origin).trimEnd('/')) {
            // Each instance has its own numbers for the languages.
            language = null
        }
        model.author.value = account
    }

    // The language

    /** The language of what is changed here, or null for something new. */
    private val presentLanguage get() = intent.getIntExtra(EXTRA_LANGUAGE, NO_LANGUAGE).takeIf { it != NO_LANGUAGE }

    /** The numbers of those that can be chosen. */
    protected open val allowedLanguages get() = model.allowedLanguages

    /** Those that can be chosen, as far as they are known. */
    protected fun getLanguages(): List<LemmyLanguage> = model.languages.value.orEmpty().filter { it.id in allowedLanguages }

    /** What the language is called that this will have, or null while only the instance could tell. */
    protected fun getLanguageName(): String? {
        val number = language ?: presentLanguage ?: return getString(R.string.composer_language_automatic)
        return model.languages.value.orEmpty().find { it.id == number }?.name
    }

    /** Lets the author choose a language as soon as they are known. */
    protected fun chooseLanguage() {
        val languages = getLanguages()
        model.isLanguageWanted = languages.isEmpty()
        if (languages.isEmpty()) {
            model.loadLanguages()
            return
        }
        // What has a language keeps one.
        val choices = (if (presentLanguage == null) listOf(null) else emptyList()) + languages
        val names = choices.map { it?.name ?: getString(R.string.composer_language_automatic) }
        val current = choices.indexOfFirst { it?.id == (language ?: presentLanguage) }
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.settings_language_title)
            .setSingleChoiceItems(names.toTypedArray(), current) { dialog, index ->
                language = choices[index]?.id
                invalidateOptionsMenu()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // Files

    protected fun chooseFile(purpose: ComposerModel.Purpose) {
        if (model.author.value == null) {
            page.author.callOnClick()
            return
        }
        this.purpose = purpose
        val known = if (purpose == ComposerModel.Purpose.TEXT) model.uploaded.map { it.address } else emptyList()
        MediaSourceBottomSheetFragment.show(supportFragmentManager, purpose == ComposerModel.Purpose.LINK, known)
    }

    override fun onFileWanted() {
        try {
            pickMedia.launch(purpose == ComposerModel.Purpose.TEXT)
        } catch (e: ActivityNotFoundException) {
            say(getString(R.string.no_file_picker_available))
        }
    }

    override fun onCameraWanted(isVideo: Boolean) {
        try {
            val file = File.createTempFile("captured", if (isVideo) ".mp4" else ".jpg", getExternalFilesDir(Environment.DIRECTORY_PICTURES))
            val address = FileProvider.getUriForFile(this, "$packageName.provider", file)
            cameraFile = address
            (if (isVideo) recordVideo else takePicture).launch(address)
        } catch (e: IOException) {
            say(getString(R.string.error_creating_temp_file))
        } catch (e: ActivityNotFoundException) {
            say(getString(R.string.no_camera_available))
        }
    }

    override fun onKnownPictureChosen(address: String) = insertPicture(address)

    private fun onCameraClosed(hasFile: Boolean) {
        val file = cameraFile
        if (hasFile && file != null) {
            addFiles(listOf(file))
        }
    }

    private fun addFiles(files: List<Uri>) {
        if (files.isNotEmpty()) {
            model.upload(files, purpose)
        }
    }

    private fun listenToUploads() {
        model.upload.observe(this) { upload ->
            page.upload.isVisible = upload != null
            if (upload != null) {
                val failure = upload.failure
                val percent = upload.percent
                page.uploadText.text = when {
                    failure != null -> getString(R.string.upload_failed, failure.describe(this))
                    percent == null -> getString(R.string.uploading_file)
                    // The instance still has to look through it.
                    percent == 100 -> getString(R.string.upload_processing)
                    else -> getString(R.string.uploading_file_percent, percent)
                }
                page.uploadRetry.isVisible = failure != null
            }
        }
        page.uploadRetry.setOnClickListener { model.retryUpload() }
        page.uploadCancel.setOnClickListener { model.cancelUpload() }
        model.arrived.observe(this) { uploads ->
            if (uploads.isNotEmpty()) {
                model.arrived.value = emptyList()
                for (upload in uploads) {
                    if (upload.purpose == ComposerModel.Purpose.TEXT) insertPicture(upload.media!!.address) else onUploaded(upload)
                }
                if (uploads.any { it.media!!.isReduced }) {
                    say(getString(R.string.upload_reduced))
                }
            }
        }
        // A picture from the keyboard or the clipboard.
        ViewCompat.setOnReceiveContentListener(page.text, arrayOf("image/*")) { _, payload ->
            val (files, rest) = payload.partition { it.uri != null }.let { it.first to it.second }
            if (files != null && model.author.value != null) {
                model.upload((0 until files.clip.itemCount).map { files.clip.getItemAt(it).uri }, ComposerModel.Purpose.TEXT)
            }
            rest
        }
    }

    private fun insertPicture(address: String) = formatting.edit { text, start, end -> MarkdownEdits.picture(text, start, end, address) }

    // Names

    private var onNameChosen: (Suggestion) -> Unit = {}

    private fun listenToMentions() {
        peopleSearch = NameSearch.people { people ->
            showSuggestions(people.map { Suggestion(it.fullName, it.actorId, it.iconUrl) })
        }
        communitySearch = NameSearch.communities(
            SharedPreferencesUtils.isNsfwAllowed(settings, nsfwSettings, currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null))) {
            showSuggestions(it.map { community -> Suggestion(community.fullName, community.actorId, community.iconUrl) })
        }
        page.text.doAfterTextChanged { lookForMention() }
    }

    private class Suggestion(val fullName: String, val address: String, val icon: String?)

    private fun findMention(): Mention? {
        val cursor = page.text.selectionEnd
        return if (cursor < 0 || cursor != page.text.selectionStart) null else Mention.find(page.text.text, cursor)
    }

    private fun lookForMention() {
        val mention = findMention()
        suggest(if (mention?.isCommunity == true) communitySearch else peopleSearch, mention?.name.orEmpty()) { name ->
            findMention()?.let { formatting.apply(it.complete(page.text.text, name.fullName, name.address)) }
        }
    }

    /** Offers people whose names begin like [typed], above the keyboard. */
    protected fun suggestPeople(typed: String, onChosen: (String) -> Unit) = suggest(peopleSearch, typed) { onChosen(it.fullName) }

    private fun suggest(search: NameSearch<*>, typed: String, onChosen: (Suggestion) -> Unit) {
        peopleSearch.stop()
        communitySearch.stop()
        onNameChosen = onChosen
        val author = model.author.value
        if (typed.isEmpty() || author == null) {
            page.suggestionScroller.isVisible = false
        } else {
            search.look(clients.forAccount(author.instance_url, author.accessToken), author.accessToken, typed)
        }
    }

    private fun showSuggestions(names: List<Suggestion>) {
        page.suggestions.removeAllViews()
        page.suggestionScroller.isVisible = names.isNotEmpty()
        page.suggestionScroller.scrollTo(0, 0)
        for (name in names.take(10)) {
            val row = ItemNameSuggestionBinding.inflate(LayoutInflater.from(this), page.suggestions, true)
            row.name.text = name.fullName
            row.name.setTextColor(theme.primaryTextColor)
            typeface?.let(row.name::setTypeface)
            Utils.showIcon(row.icon, name.icon)
            row.root.setOnClickListener {
                onNameChosen(name)
                page.suggestionScroller.isVisible = false
            }
        }
    }

    // Drafts

    /** Whether the draft may take the place of what the screen begins with. */
    protected open val isDraftWanted get() = isEmpty(original)

    /** Whether the user goes on here with what they have just written elsewhere. The draft takes it there and back. */
    protected open val isDraftExpected get() = false

    /** Shows the draft, if there is one. Returns its author. */
    private fun restoreDraft(): String? {
        val stored = Drafts.load(this, draftKey) ?: return null
        if (!isDraftWanted) {
            isPlaceTaken = true
            return null
        }
        draft = stored.content
        showContent(draft)
        if (!isDraftExpected) {
            say(getString(R.string.comment_draft_restored), R.string.comment_draft_discard) {
                Drafts.delete(this, draftKey)
                draft = ""
                showContent(original)
            }
        }
        return stored.author
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing && !isChangingConfigurations) {
            // The system may end the app before the user comes back.
            backUp()
        }
    }

    /** Keeps what was entered so far, unless that would cost another draft. */
    private fun backUp() {
        val content = readContent()
        if (content != original && !isEmpty(content) && !isPlaceTaken) {
            keepDraft(content)
        }
    }

    private fun keepDraft(content: String) {
        draft = content
        isPlaceTaken = false
        Drafts.save(this, draftKey, content, model.author.value?.accountName.orEmpty())
    }

    private fun submit() {
        val isUploading = model.upload.value?.let { it.failure == null } == true
        val problem = if (isUploading) R.string.upload_wait else findProblem()
        if (problem != null) {
            say(getString(problem))
        } else if (model.author.value == null) {
            page.author.callOnClick()
        } else if (model.isSending.value != true) {
            Utils.hideKeyboard(this)
            backUp()
            send(draftKey.takeUnless { isPlaceTaken })
        }
    }

    private fun leave() {
        val content = readContent()
        if (model.isSending.value == true || content == draft) {
            finish()
        } else if (content == original || isEmpty(content)) {
            discard()
        } else if (isDraftExpected) {
            keepDraft(content)
            finish()
        } else {
            MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.comment_draft_save_title)
                .setMessage(if (isPlaceTaken) R.string.draft_replace_detail else R.string.draft_save_detail)
                .setPositiveButton(R.string.comment_draft_save) { _, _ ->
                    keepDraft(content)
                    finish()
                }
                .setNegativeButton(R.string.comment_draft_discard) { _, _ -> discard() }
                .setNeutralButton(R.string.cancel, null)
                .show()
        }
    }

    private fun discard() {
        if (draft.isNotEmpty()) {
            Drafts.delete(this, draftKey)
        }
        model.removeUnused("")
        finish()
    }

    // The screen

    /** Repeats a text that is answered, to write something below it. */
    protected fun quote(text: String) = formatting.edit { written, start, end -> MarkdownEdits.quotation(written, start, end, text) }

    /** Brings up the keyboard for a field. */
    protected fun write(field: EditText = page.text) {
        field.requestFocus()
        field.post {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(field, 0)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(ORIGIN_STATE, origin)
        outState.putString(DRAFT_KEY_STATE, draftKey)
        outState.putString(ORIGINAL_STATE, original)
        outState.putString(DRAFT_STATE, draft)
        outState.putBoolean(PLACE_TAKEN_STATE, isPlaceTaken)
        outState.putString(AUTHOR_STATE, model.author.value?.accountName)
        outState.putParcelable(CAMERA_FILE_STATE, cameraFile)
        outState.putInt(PURPOSE_STATE, purpose.ordinal)
        outState.putInt(LANGUAGE_STATE, language ?: NO_LANGUAGE)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.composer, menu)
        applyMenuItemTheme(menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val send = menu.findItem(R.id.action_send)
        send.isEnabled = model.isSending.value != true
        send.icon?.alpha = if (send.isEnabled) 255 else 130
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        android.R.id.home -> {
            leave()
            true
        }
        R.id.action_preview -> {
            preview.launch(MarkdownActivity.preview(this, page.text.text.toString()))
            true
        }
        R.id.action_send -> {
            submit()
            true
        }
        R.id.action_language -> {
            chooseLanguage()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        page.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(page.appbar, null, page.toolbar)
        page.progress.setIndicatorColor(theme.colorAccent)
        page.formattingScroller.setBackgroundColor(theme.backgroundColor)
        for (text in listOf(page.authorName, page.text, page.uploadText)) {
            applyTo(text)
        }
        contentTypeface?.let(page.text::setTypeface)
        for (button in listOf(page.uploadRetry, page.uploadCancel)) {
            button.setTextColor(theme.colorAccent)
            typeface?.let(button::setTypeface)
        }
    }

    protected fun applyTo(text: TextView) {
        text.setTextColor(theme.primaryTextColor)
        text.setHintTextColor(theme.secondaryTextColor)
        typeface?.let(text::setTypeface)
    }

    /** @see launch with whether several files can be chosen, which are pictures only then */
    private class PickMedia : ActivityResultContract<Boolean, List<Uri>>() {
        override fun createIntent(context: Context, input: Boolean): Intent {
            val intent = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, input)
            return if (input) intent.setType("image/*")
            else intent.setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
        }

        override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> {
            if (resultCode != Activity.RESULT_OK || intent == null) {
                return emptyList()
            }
            val clip = intent.clipData
            return if (clip == null) listOfNotNull(intent.data) else (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
        }
    }

    protected companion object {
        /** The number of the language that something has which is changed. */
        const val EXTRA_LANGUAGE = "language"
        private const val NO_LANGUAGE = -1
        private const val ORIGIN_STATE = "origin"
        private const val DRAFT_KEY_STATE = "draft_key"
        private const val ORIGINAL_STATE = "original"
        private const val DRAFT_STATE = "draft"
        private const val PLACE_TAKEN_STATE = "place_taken"
        private const val AUTHOR_STATE = "author"
        private const val CAMERA_FILE_STATE = "camera_file"
        private const val PURPOSE_STATE = "purpose"
        private const val LANGUAGE_STATE = "language"
    }
}
