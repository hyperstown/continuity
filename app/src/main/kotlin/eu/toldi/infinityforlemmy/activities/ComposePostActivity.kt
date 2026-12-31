package eu.toldi.infinityforlemmy.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.Account
import eu.toldi.infinityforlemmy.bottomsheetfragments.CrosspostsBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.PostTypeBottomSheetFragment
import eu.toldi.infinityforlemmy.composer.ComposerModel
import eu.toldi.infinityforlemmy.composer.Drafts
import eu.toldi.infinityforlemmy.composer.PostComposerModel
import eu.toldi.infinityforlemmy.composer.PostForm
import eu.toldi.infinityforlemmy.composer.PostType
import eu.toldi.infinityforlemmy.databinding.ComposerPostBinding
import eu.toldi.infinityforlemmy.network.VideoFrame
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher
import eu.toldi.infinityforlemmy.subreddit.SubredditData
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData
import eu.toldi.infinityforlemmy.utils.LemmyImage
import eu.toldi.infinityforlemmy.utils.MagnetLink
import eu.toldi.infinityforlemmy.utils.MediaKind
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import org.json.JSONObject

/** Writes a new post, or changes one. */
class ComposePostActivity : ComposerActivity() {
    @Inject lateinit var enricher: PostEnricher

    private lateinit var fields: ComposerPostBinding
    /** What has no field of its own, such as the community. */
    private var form = PostForm()
    private var shownMedia = ""

    override val model by lazy { ViewModelProvider(this)[PostComposerModel::class.java] }
    override val draftType = Drafts.POST
    override val draftTarget get() = intent.getStringExtra(EXTRA_TARGET) ?: NEW
    // Drafts of a change or a crosspost are about nothing else. Who has chosen what to write wants to begin with that.
    override val isDraftWanted get() = if (isTyped) isContinuing else super.isDraftWanted || draftTarget != NEW
    /** Whether there is only what belongs to one type of posts. */
    private val isTyped by lazy { PostForm.fromJson(JSONObject(intent.getStringExtra(EXTRA_FORM) ?: "{}")).type != null }
    private val isContinuing get() = intent.getBooleanExtra(EXTRA_CONTINUES, false)
    val type get() = form.type

    private val chooseCommunity = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val community: SubscribedSubredditData? = result.data?.getParcelableExtra(SubredditSelectionActivity.EXTRA_RETURN_COMMUNITY_DATA)
        if (result.resultCode == Activity.RESULT_OK && community != null) {
            form = form.copy(community = community.qualified_name)
            model.lookUp(form.community)
            showCommunity()
        }
    }

    companion object {
        private const val EXTRA_FORM = "form"
        private const val EXTRA_TARGET = "target"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_CONTINUES = "continues"
        private const val FORM_STATE = "form"
        private const val NEW = "new"

        /**
         * With everything that a post can have.
         *
         * @param community the full name of the community to post in, or null to have it chosen
         */
        @JvmStatic
        fun create(context: Context, community: String?): Intent =
            intent(context, PostForm(community = community.orEmpty()), getTarget(community), R.string.submit_post)

        /** With what belongs to the type. */
        fun create(context: Context, community: String?, type: PostType): Intent =
            intent(context, PostForm(community = community.orEmpty(), type = type), getTarget(community), R.string.submit_post)

        /** To go on with the draft that [findDraft] has found. */
        fun continueDraft(context: Context, community: String?): Intent =
            // The draft brings its own type.
            create(context, community, PostType.TEXT).putExtra(EXTRA_CONTINUES, true)

        /**
         * What was written last for the community, or without knowing which one, but not sent.
         *
         * @param account the full name of the current account
         * @param instance the address of the instance that the app shows
         */
        @JvmStatic
        fun findDraft(context: Context, account: String?, instance: String, community: String?): PostForm? =
            Drafts.load(context, Drafts.key(account, instance, Drafts.POST, getTarget(community)))?.let { PostForm.fromJson(JSONObject(it.content)) }

        private fun getTarget(community: String?) = if (community == null) NEW else "$NEW:$community"

        /** @param file a picture or video to begin with, which the intent then gives access to */
        @JvmStatic
        fun share(context: Context, form: PostForm, file: Uri?): Intent =
            intent(context, form, NEW, R.string.submit_post).setData(file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        @JvmStatic
        fun edit(context: Context, post: Post): Intent =
            intent(context, PostForm.edit(post), "edit:${post.id}", R.string.edit_post_activity_label).putExtra(EXTRA_LANGUAGE, post.languageId)

        @JvmStatic
        fun crosspost(context: Context, post: Post): Intent =
            intent(context, PostForm.crosspost(post), "crosspost:${post.id}", R.string.submit_crosspost_activity_label)

        private fun intent(context: Context, form: PostForm, target: String, title: Int) = Intent(context, ComposePostActivity::class.java)
            .putExtra(EXTRA_FORM, form.toJson().toString()).putExtra(EXTRA_TARGET, target).putExtra(EXTRA_TITLE, title)
    }

    override fun inject() = (application as Infinity).appComponent.inject(this)

    override fun onCreateContent(above: ViewGroup, below: ViewGroup, savedInstanceState: Bundle?) {
        setTitle(intent.getIntExtra(EXTRA_TITLE, R.string.submit_post))
        fields = ComposerPostBinding.inflate(layoutInflater, below, true)
        model.enricher = enricher
        page.text.setHint(R.string.post_text_optional_hint)
        // One line for the keyboard, whose Enter key goes on to the next field, but several to look at.
        fields.title.setHorizontallyScrolling(false)
        fields.title.maxLines = 6

        val shown = JSONObject(savedInstanceState?.getString(FORM_STATE) ?: intent.getStringExtra(EXTRA_FORM) ?: "{}")
        if (savedInstanceState == null) {
            showContent(shown.toString())
        } else {
            form = PostForm.fromJson(shown)
            showType()
        }
        // Only its author can change a post, and it stays where it is.
        page.author.isVisible = form.isNew
        fields.community.isEnabled = form.isNew

        fields.community.setOnClickListener {
            chooseCommunity.launch(Intent(this, SubredditSelectionActivity::class.java)
                .putExtra(SubredditSelectionActivity.EXTRA_SPECIFIED_ACCOUNT, model.author.value))
        }
        fields.rules.setOnClickListener {
            // Lemmy has no list of rules: communities write them into their description.
            model.community.value?.let { startActivity(MarkdownActivity.show(this, form.community, it.description)) }
        }
        fields.nsfw.setOnClickListener { form = form.copy(isNsfw = fields.nsfw.isChecked) }
        fields.language.setOnClickListener { chooseLanguage() }
        fields.title.doAfterTextChanged { showTitleLength() }
        fields.link.doAfterTextChanged { showLink() }
        fields.removeLink.setOnClickListener { fields.link.text = null }
        fields.attach.setOnClickListener { chooseFile(ComposerModel.Purpose.LINK) }
        fields.chooseMedia.setOnClickListener { chooseFile(ComposerModel.Purpose.LINK) }
        fields.suggestTitle.setOnClickListener { read().address?.let(model::suggestTitle) }
        fields.crossposts.setOnClickListener { CrosspostsBottomSheetFragment.show(this, model.crossposts.value.orEmpty()) }
        fields.addThumbnail.setOnClickListener {
            fields.thumbnail.isVisible = true
            write(fields.thumbnail)
        }

        model.community.observe(this) { showCommunity() }
        model.communityFailure.observe(this) { showCommunity() }
        model.languages.observe(this) { showLanguage() }
        model.crossposts.observe(this) {
            fields.crossposts.isVisible = it.isNotEmpty()
            fields.crossposts.text = resources.getQuantityString(R.plurals.post_link_known, it.size, it.size)
        }
        model.isLookingForTitle.observe(this) { fields.suggestTitle.isEnabled = !it }
        model.suggestedTitle.observe(this) { title ->
            if (title != null) {
                model.suggestedTitle.value = null
                fields.title.setText(title)
                fields.title.setSelection(title.length)
            }
        }
        if (savedInstanceState == null) {
            val file = intent.data
            if (file != null) {
                onceAuthorIsKnown { model.upload(listOf(file), ComposerModel.Purpose.LINK) }
            } else if (form.type == PostType.MEDIA) {
                onceAuthorIsKnown { chooseFile(ComposerModel.Purpose.LINK) }
            } else if (form.isNew && form.community.isNotEmpty() && form.title.isEmpty()) {
                write(fields.title)
            }
        }
    }

    /** Files can only be sent once the account is known. */
    private fun onceAuthorIsKnown(action: () -> Unit) = model.author.observe(this, object : Observer<Account?> {
        override fun onChanged(author: Account?) {
            if (author != null) {
                model.author.removeObserver(this)
                action()
            }
        }
    })

    override fun onAuthorChanged(author: Account) = model.lookUp(form.community)

    // The community

    private fun showCommunity() {
        val community = model.community.value
        val failure = model.communityFailure.value
        fields.communityName.text = form.community
        fields.rules.isVisible = !community?.description.isNullOrEmpty()
        Utils.showIcon(fields.communityIcon, community?.iconUrl)
        val notice = when {
            failure != null -> failure.describe(this)
            community == null -> null
            community.isRemoved || community.isDeleted -> getString(R.string.post_community_gone)
            isClosed(community) -> getString(R.string.post_community_restricted)
            else -> null
        }
        fields.communityNotice.text = notice
        fields.communityNotice.isVisible = notice != null
        // The instance marks everything there itself.
        val isNsfwPlace = community?.isNsfw == true
        fields.nsfw.isChecked = isNsfwPlace || form.isNsfw
        fields.nsfw.isEnabled = !isNsfwPlace
        showLanguage()
    }

    /** Whether only moderators can post there, and the author is none of them. */
    private fun isClosed(community: SubredditData) = community.isPostingRestrictedToMods
        && community.moderators.none { it.qualifiedName.equals(model.author.value?.accountName, true) }

    // The language

    override var language: Int?
        get() = form.languageId
        set(value) {
            form = form.copy(languageId = value)
            showLanguage()
        }

    /** Lemmy only looks at what the community allows. Most of them allow everything that their instance does. */
    override val allowedLanguages get() = model.community.value?.languages.orEmpty().ifEmpty { super.allowedLanguages }

    private fun showLanguage() {
        val languages = getLanguages()
        if (languages.isNotEmpty() && languages.none { it.id == form.languageId }) {
            form = form.copy(languageId = null)
        }
        val name = getLanguageName()
        fields.language.text = getString(R.string.composer_language, name.orEmpty())
        fields.language.isVisible = name != null
    }

    // The type

    /** Shows the fields of another type. What is in the others comes back along with them. */
    fun changeType(type: PostType) {
        form = form.copy(type = type)
        showType()
        showLink()
        if (type == PostType.MEDIA && read().link.isEmpty()) {
            chooseFile(ComposerModel.Purpose.LINK)
        }
    }

    private fun showType() {
        val type = form.type
        supportActionBar?.subtitle = type?.let { getString(it.title) }
        fields.linkDivider.isVisible = type != PostType.TEXT
        fields.linkRow.isVisible = type != PostType.TEXT
        fields.link.isVisible = type != PostType.MEDIA
        fields.link.setHint(if (type == PostType.LINK) R.string.link_hint else R.string.post_link_optional_hint)
        fields.chooseMedia.isVisible = type == PostType.MEDIA
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_type).isVisible = isTyped
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_type) {
            PostTypeBottomSheetFragment().show(supportFragmentManager, null)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // The fields

    /** Leaves out what does not belong to the type. */
    private fun read(): PostForm {
        val link = fields.link.text.toString()
        val hasLink = when (form.type) {
            null, PostType.LINK -> true
            PostType.MEDIA -> PostForm.isMedia(link)
            PostType.TEXT -> false
        }
        fun String.ifLinked() = if (hasLink) this else ""
        return form.copy(title = fields.title.text.toString(), link = link.ifLinked(), altText = fields.altText.text.toString().ifLinked(),
            thumbnail = fields.thumbnail.text.toString().ifLinked(), text = page.text.text.toString())
    }

    override fun readContent(): String = read().toJson().toString()

    override fun isEmpty(content: String) = PostForm.fromJson(JSONObject(content)).isEmpty

    override fun showContent(content: String) {
        form = PostForm.fromJson(JSONObject(content)).let { it.copy(type = if (isTyped) it.type ?: it.guessType() else null) }
        for ((field, text) in listOf(fields.title to form.title, fields.link to form.link, fields.altText to form.altText,
            fields.thumbnail to form.thumbnail, page.text to form.text)) {
            field.setText(text)
        }
        model.lookUp(form.community)
        showCommunity()
        showTitleLength()
        showType()
        showLink()
    }

    private fun showTitleLength() {
        val length = PostForm.lengthOf(fields.title.text.toString())
        fields.titleLength.isVisible = length > PostForm.MAX_TITLE * 3 / 4
        fields.titleLength.text = getString(R.string.post_title_length, length, PostForm.MAX_TITLE)
        fields.titleLength.setTextColor(if (length > PostForm.MAX_TITLE) theme.downvoted else theme.secondaryTextColor)
    }

    private fun showLink() {
        val address = read().address.orEmpty()
        val isMedia = form.type == PostType.MEDIA
        val kind = MediaKind.of(null, address).takeIf { it != MediaKind.NONE || !isMedia || address.isEmpty() } ?: MediaKind.IMAGE
        val isPage = address.isNotEmpty() && kind == MediaKind.NONE && !MagnetLink.isOne(address)
        fields.removeLink.isVisible = if (isMedia) address.isNotEmpty() else fields.link.length() > 0
        fields.attach.isVisible = form.type == null && fields.link.length() == 0
        fields.chooseMedia.setText(if (address.isEmpty()) R.string.post_attach_media else R.string.post_replace_media)
        fields.linkActions.isVisible = isPage || MagnetLink.nameOf(address) != null
        fields.addThumbnail.isVisible = isPage
        if (form.isNew) {
            model.findCrossposts(address)
        }
        fields.thumbnail.isVisible = isPage && fields.thumbnail.length() > 0
        val isPicture = kind == MediaKind.IMAGE || kind == MediaKind.GIF
        fields.altText.isVisible = address.isNotEmpty() && (isPicture || fields.altText.length() > 0)
        fields.picture.isVisible = isPicture || kind == MediaKind.VIDEO
        if (fields.picture.isVisible && address != shownMedia) {
            shownMedia = address
            val size = (200 * resources.displayMetrics.density).toInt()
            val picture = if (isPicture) LemmyImage.thumbnail(address, size) else LemmyImage.still(address, size) ?: VideoFrame(address)
            Glide.with(this).load(picture)
                .fitCenter().override(resources.displayMetrics.widthPixels, size).into(fields.picture)
        }
    }

    override fun onUploaded(upload: ComposerModel.Upload) {
        fields.link.setText(upload.media!!.address)
        write(if (fields.title.length() == 0) fields.title else fields.altText)
    }

    // Sending

    override fun findProblem() = read().findProblem()

    override fun send(draft: String?) = model.send(read(), draft)

    override fun onSent() {
        val post = model.sent
        if (form.isNew && post != null) {
            val author = model.author.value!!
            startActivity(when {
                author.accountName == currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null) ->
                    ViewPostDetailActivity.intent(this, post)
                // The app goes on as the account that is signed in, or as none.
                author.instance_url.trimEnd('/') == clients.baseURL -> ViewPostDetailActivity.intent(this, post.id, 0)
                else -> Intent(this, LinkResolverActivity::class.java).setData(Uri.parse(post.permalink))
            })
        } else {
            Toast.makeText(this, R.string.edit_success, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(FORM_STATE, form.toJson().toString())
    }

    override fun applyCustomTheme() {
        super.applyCustomTheme()
        for (text in listOf(fields.communityName, fields.title, fields.link, fields.altText, fields.thumbnail)) {
            applyTo(text)
        }
        titleTypeface?.let(fields.title::setTypeface)
        fields.communityNotice.setTextColor(theme.secondaryTextColor)
        for (divider in listOf(fields.titleDivider, fields.linkDivider, fields.textDivider)) {
            divider.dividerColor = theme.dividerColor
        }
        for (button in listOf(fields.rules, fields.suggestTitle, fields.addThumbnail, fields.crossposts, fields.chooseMedia)) {
            button.setTextColor(theme.colorAccent)
            typeface?.let(button::setTypeface)
        }
        fields.chooseMedia.iconTint = ColorStateList.valueOf(theme.colorAccent)
        for (button in listOf(fields.removeLink, fields.attach)) {
            ImageViewCompat.setImageTintList(button, ColorStateList.valueOf(theme.primaryIconColor))
        }
        val isOn = intArrayOf(android.R.attr.state_checked)
        for (chip in listOf(fields.nsfw, fields.language)) {
            chip.chipBackgroundColor = ColorStateList(arrayOf(isOn, intArrayOf()), intArrayOf(theme.nsfwBackgroundColor, theme.backgroundColor))
            chip.setTextColor(ColorStateList(arrayOf(isOn, intArrayOf()), intArrayOf(theme.nsfwTextColor, theme.primaryTextColor)))
            chip.chipStrokeColor = ColorStateList.valueOf(theme.dividerColor)
            chip.checkedIconTint = ColorStateList.valueOf(theme.nsfwTextColor)
            typeface?.let(chip::setTypeface)
        }
    }
}
