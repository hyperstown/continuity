package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.comment.Comment
import eu.toldi.infinityforlemmy.composer.CommentComposerModel
import eu.toldi.infinityforlemmy.composer.Drafts
import eu.toldi.infinityforlemmy.databinding.ComposerParentBinding
import eu.toldi.infinityforlemmy.markdown.MarkdownBlocks
import eu.toldi.infinityforlemmy.markdown.TitleMarkdown
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils

/** Comments on a post, answers a comment, or changes one. */
class ComposeCommentActivity : ComposerActivity() {
    private val post get() = intent.getIntExtra(EXTRA_POST, 0)
    /** The comment to answer or to change, or 0. */
    private val comment get() = intent.getIntExtra(EXTRA_COMMENT, 0)
    private val isChange get() = intent.getBooleanExtra(EXTRA_IS_CHANGE, false)

    override val model by lazy { ViewModelProvider(this)[CommentComposerModel::class.java] }
    override val draftType get() = if (isChange) Drafts.EDIT else Drafts.REPLY
    override val draftTarget get() = if (comment == 0) "post:$post" else "comment:$comment"
    override val isDraftWanted get() = true

    companion object {
        private const val EXTRA_POST = "post"
        private const val EXTRA_COMMENT = "comment"
        private const val EXTRA_IS_CHANGE = "is_change"
        private const val EXTRA_PERMALINK = "permalink"
        private const val EXTRA_HEADING = "heading"
        private const val EXTRA_TEXT = "text"
        private const val MAX_TEXT = 10_000

        @JvmStatic
        fun comment(context: Context, post: Post): Intent = Intent(context, ComposeCommentActivity::class.java)
            .putExtra(EXTRA_POST, post.id).putExtra(EXTRA_PERMALINK, post.permalink)
            .putExtra(EXTRA_HEADING, post.title).putExtra(EXTRA_TEXT, post.selfText)

        @JvmStatic
        fun reply(context: Context, comment: Comment): Intent = Intent(context, ComposeCommentActivity::class.java)
            .putExtra(EXTRA_POST, comment.postId).putExtra(EXTRA_COMMENT, comment.id).putExtra(EXTRA_PERMALINK, comment.link)
            .putExtra(EXTRA_HEADING, comment.author.qualifiedName).putExtra(EXTRA_TEXT, comment.text)

        @JvmStatic
        fun edit(context: Context, comment: Comment): Intent = Intent(context, ComposeCommentActivity::class.java)
            .putExtra(EXTRA_COMMENT, comment.id).putExtra(EXTRA_IS_CHANGE, true).putExtra(EXTRA_TEXT, comment.text)
            .putExtra(EXTRA_LANGUAGE, comment.language)
    }

    override fun inject() = (application as Infinity).appComponent.inject(this)

    override fun onCreateContent(above: ViewGroup, below: ViewGroup, savedInstanceState: Bundle?) {
        setTitle(when {
            isChange -> R.string.edit_comment_activity_label
            comment != 0 -> R.string.comment_activity_label_is_replying
            else -> R.string.comment_activity_label
        })
        page.text.setHint(R.string.write_comment_hint)
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        if (isChange) {
            // Only its author can change it.
            page.author.isVisible = false
            if (savedInstanceState == null) {
                showContent(text)
            }
        } else {
            showParent(ComposerParentBinding.inflate(layoutInflater, above, true), text)
        }
        write()
    }

    private fun showParent(parent: ComposerParentBinding, text: String) {
        val heading = intent.getStringExtra(EXTRA_HEADING).orEmpty()
        parent.heading.text = if (comment == 0) TitleMarkdown.read(heading, this) else heading
        parent.heading.setTextColor(if (comment == 0) theme.postTitleColor else theme.username)
        (if (comment == 0) titleTypeface else typeface)?.let(parent.heading::setTypeface)
        parent.blocks.isVisible = text.isNotBlank()
        parent.blocks.isNestedScrollingEnabled = false
        MarkdownBlocks(this, parent.blocks, settings, if (comment == 0) theme.postContentColor else theme.commentColor).show(text)
        parent.quote.isVisible = text.isNotBlank()
        parent.quote.setTextColor(theme.colorAccent)
        typeface?.let(parent.quote::setTypeface)
        parent.quote.setOnClickListener { quote(text) }
        parent.divider.dividerColor = theme.dividerColor
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_language).setVisible(true).title =
            getLanguageName()?.let { getString(R.string.composer_language, it) } ?: getString(R.string.settings_language_title)
        return super.onPrepareOptionsMenu(menu)
    }

    override fun readContent() = page.text.text.toString()

    override fun showContent(content: String) {
        page.text.setText(content)
        page.text.setSelection(page.text.length())
    }

    override fun isEmpty(content: String) = content.isBlank()

    override fun findProblem(): Int? {
        val text = readContent().trimEnd()
        return when {
            text.isBlank() -> R.string.comment_content_required
            text.codePointCount(0, text.length) > MAX_TEXT -> R.string.comment_text_too_long
            else -> null
        }
    }

    override fun send(draft: String?) {
        val text = readContent().trimEnd()
        if (isChange) {
            model.change(comment, text, language, draft)
        } else {
            val target = CommentComposerModel.Target(post, comment, intent.getStringExtra(EXTRA_PERMALINK).orEmpty(), origin,
                currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null),
                currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null))
            model.answer(target, text, language, draft)
        }
    }

    override fun onSent() {
        Toast.makeText(this, if (isChange) R.string.edit_success else R.string.send_comment_success, Toast.LENGTH_SHORT).show()
    }
}
