package eu.toldi.infinityforlemmy.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.Account
import eu.toldi.infinityforlemmy.account.LemmyLanguage
import eu.toldi.infinityforlemmy.bottomsheetfragments.CrosspostsBottomSheetFragment
import eu.toldi.infinityforlemmy.composer.ComposerModel
import eu.toldi.infinityforlemmy.composer.Drafts
import eu.toldi.infinityforlemmy.composer.PostComposerModel
import eu.toldi.infinityforlemmy.composer.PostForm
import eu.toldi.infinityforlemmy.databinding.ComposerPostBinding
import eu.toldi.infinityforlemmy.network.VideoFrame
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.enrich.PostEnricher
import eu.toldi.infinityforlemmy.subreddit.SubredditData
import eu.toldi.infinityforlemmy.subscribedsubreddit.SubscribedSubredditData
import eu.toldi.infinityforlemmy.utils.LemmyImage
import eu.toldi.infinityforlemmy.utils.MediaKind
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import org.json.JSONObject
import javax.inject.Inject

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
    // Drafts of a change or a crosspost are about nothing else.
    override val isDraftWanted get() = super.isDraftWanted || draftTarget != NEW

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
        private const val FORM_STATE = "form"
        private const val NEW = "new"

        /** @param community the full name of the community to post in, or null to have it chosen */
        @JvmStatic
        fun create(context: Context, community: String?): Intent =
            intent(context, PostForm(community = community.orEmpty()), if (community == null) NEW else "$NEW:$community", R.string.submit_post)

        /** @param file a picture or video to begin with, which the intent then gives access to */
        @JvmStatic
        fun share(context: Context, form: PostForm, file: Uri?): Intent =
            intent(context, form, NEW, R.string.submit_post).setData(file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        @JvmStatic
        fun edit(context: Context, post: Post): Intent = intent(context, PostForm.edit(post), "edit:${post.id}", R.string.edit_post_activity_label)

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
        if (savedInstanceState == null) showContent(shown.toString()) else form = PostForm.fromJson(shown)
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
            intent.data?.let { file ->
                // It can only be sent once the account is known.
                model.author.observe(this, object : Observer<Account?> {
                    override fun onChanged(author: Account?) {
                        if (author != null) {
                            model.author.removeObserver(this)
                            model.upload(listOf(file), ComposerModel.Purpose.LINK)
                        }
                    }
                })
            }
            if (form.isNew && form.community.isNotEmpty() && form.title.isEmpty()) {
                write(fields.title)
            }
        }
    }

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

    /** Those that the community allows. */
    private fun getLanguages(): List<LemmyLanguage> {
        val allowed = model.community.value?.languages.orEmpty()
        return model.languages.value.orEmpty().filter { allowed.isEmpty() || it.id in allowed }
    }

    private fun showLanguage() {
        val languages = getLanguages()
        if (languages.isNotEmpty() && form.isNew && languages.none { it.id == form.languageId }) {
            form = form.copy(languageId = null)
        }
        val name = languages.find { it.id == form.languageId }?.name
        fields.language.text = getString(R.string.post_language, name ?: getString(R.string.post_language_automatic))
        // Only the instance knows what to call it.
        fields.language.isVisible = form.languageId == null || name != null
    }

    private fun chooseLanguage() {
        val languages = getLanguages()
        if (languages.isEmpty()) {
            say(getString(R.string.post_language_unavailable))
            model.lookUp(form.community)
            return
        }
        // A post that has a language keeps one.
        val choices = (if (form.isNew) listOf(null) else emptyList()) + languages
        val names = choices.map { it?.name ?: getString(R.string.post_language_automatic) }
        MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.post_language_title)
            .setSingleChoiceItems(names.toTypedArray(), choices.indexOfFirst { it?.id == form.languageId }) { dialog, index ->
                form = form.copy(languageId = choices[index]?.id)
                showLanguage()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // The fields

    private fun read() = form.copy(title = fields.title.text.toString(), link = fields.link.text.toString(),
        altText = fields.altText.text.toString(), thumbnail = fields.thumbnail.text.toString(), text = page.text.text.toString())

    override fun readContent(): String = read().toJson().toString()

    override fun isEmpty(content: String) = PostForm.fromJson(JSONObject(content)).isEmpty

    override fun showContent(content: String) {
        form = PostForm.fromJson(JSONObject(content))
        for ((field, text) in listOf(fields.title to form.title, fields.link to form.link, fields.altText to form.altText,
            fields.thumbnail to form.thumbnail, page.text to form.text)) {
            field.setText(text)
        }
        model.lookUp(form.community)
        showCommunity()
        showTitleLength()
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
        val kind = MediaKind.of(null, address)
        val isPage = address.isNotEmpty() && kind == MediaKind.NONE && !address.startsWith("magnet:")
        fields.removeLink.isVisible = fields.link.length() > 0
        fields.attach.isVisible = fields.link.length() == 0
        fields.linkActions.isVisible = isPage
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
            Glide.with(this).load(if (isPicture) LemmyImage.thumbnail(address, size) else VideoFrame(address))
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
        for (button in listOf(fields.rules, fields.suggestTitle, fields.addThumbnail, fields.crossposts)) {
            button.setTextColor(theme.colorAccent)
            typeface?.let(button::setTypeface)
        }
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
