package eu.toldi.infinityforlemmy.composer

import android.content.res.ColorStateList
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.EditText
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.TooltipCompat
import androidx.core.widget.ImageViewCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.databinding.DialogInsertLinkBinding
import eu.toldi.infinityforlemmy.databinding.ItemFormattingButtonBinding
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The buttons below a text field that write Markdown into it.
 *
 * @param onPicture is called by the button for pictures
 */
class FormattingBar(private val field: EditText, private val row: ViewGroup, iconColor: Int, private val onPicture: () -> Unit) {
    private val context = row.context

    init {
        val inflater = LayoutInflater.from(context)
        fun add(@DrawableRes icon: Int, @StringRes name: Int, onTap: () -> Unit) {
            val button = ItemFormattingButtonBinding.inflate(inflater, row, true).root
            button.setImageResource(icon)
            ImageViewCompat.setImageTintList(button, ColorStateList.valueOf(iconColor))
            button.contentDescription = context.getString(name)
            TooltipCompat.setTooltipText(button, button.contentDescription)
            button.setOnClickListener { onTap() }
        }
        add(R.drawable.ic_image_24dp, R.string.markdown_picture) { onPicture() }
        add(R.drawable.ic_bold_black_24dp, R.string.markdown_bold) { edit { text, start, end -> MarkdownEdits.surround(text, start, end, "**") } }
        add(R.drawable.ic_italic_black_24dp, R.string.markdown_italic) { edit { text, start, end -> MarkdownEdits.surround(text, start, end, "*") } }
        add(R.drawable.ic_link_round_black_24dp, R.string.insert_link, ::askForLink)
        add(R.drawable.ic_mention_24dp, R.string.markdown_mention) { beginMention("@") }
        add(R.drawable.ic_community_link_24dp, R.string.markdown_community) { beginMention("!") }
        add(R.drawable.ic_quote_24dp, R.string.markdown_quote) { edit(MarkdownEdits::quote) }
        add(R.drawable.ic_unordered_list_black_24dp, R.string.markdown_unordered_list) { edit { text, start, end -> MarkdownEdits.list(text, start, end, false) } }
        add(R.drawable.ic_ordered_list_black_24dp, R.string.markdown_ordered_list) { edit { text, start, end -> MarkdownEdits.list(text, start, end, true) } }
        add(R.drawable.ic_title_24dp, R.string.markdown_heading) { edit(MarkdownEdits::heading) }
        add(R.drawable.ic_spoiler_black_24dp, R.string.spoiler) {
            edit { text, start, end -> MarkdownEdits.spoiler(text, start, end, context.getString(R.string.spoiler)) }
        }
        add(R.drawable.ic_code_24dp, R.string.markdown_code) { edit(MarkdownEdits::code) }
        add(R.drawable.ic_strikethrough_black_24dp, R.string.markdown_strikethrough) { edit { text, start, end -> MarkdownEdits.surround(text, start, end, "~~") } }
        add(R.drawable.ic_superscript_24dp, R.string.markdown_superscript) { edit { text, start, end -> MarkdownEdits.surround(text, start, end, "^") } }
        add(R.drawable.ic_subscript_24dp, R.string.markdown_subscript) { edit { text, start, end -> MarkdownEdits.surround(text, start, end, "~") } }
        add(R.drawable.ic_horizontal_line_24dp, R.string.markdown_horizontal_line) { edit(MarkdownEdits::horizontalLine) }
        add(R.drawable.ic_text_face_24dp, R.string.markdown_text_face, ::chooseTextFace)
        field.addTextChangedListener(ListContinuation())
    }

    /** Changes the text around the selection. */
    fun edit(change: (text: CharSequence, start: Int, end: Int) -> TextEdit) {
        val places = listOf(field.selectionStart.coerceAtLeast(0), field.selectionEnd.coerceAtLeast(0))
        apply(change(field.text, places.min(), places.max()))
    }

    fun apply(edit: TextEdit) {
        field.text.replace(edit.start, edit.end, edit.replacement)
        // A filter of the field may have shortened it.
        field.setSelection(edit.selectionStart.coerceAtMost(field.length()), edit.selectionEnd.coerceAtMost(field.length()))
        field.requestFocus()
    }

    fun insert(text: String) = edit { _, start, end -> TextEdit(start, end, text) }

    private fun beginMention(sign: String) = edit { text, start, end ->
        // In the middle of a word, it would not be a mention.
        TextEdit(start, end, if (start == 0 || text[start - 1].isWhitespace() || text[start - 1] in "([") sign else " $sign")
    }

    private fun askForLink() {
        val dialog = DialogInsertLinkBinding.inflate(LayoutInflater.from(context))
        val start = minOf(field.selectionStart, field.selectionEnd).coerceAtLeast(0)
        val end = maxOf(field.selectionStart, field.selectionEnd).coerceAtLeast(0)
        val selected = field.text.substring(start, end)
        (if (selected.toHttpUrlOrNull() != null) dialog.editLinkInsertLinkDialog else dialog.editTextInsertLinkDialog).setText(selected)
        MaterialAlertDialogBuilder(context, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.insert_link)
            .setView(dialog.root)
            .setPositiveButton(R.string.ok) { _, _ ->
                val address = dialog.editLinkInsertLinkDialog.text.toString()
                if (address.isNotBlank()) {
                    apply(MarkdownEdits.link(start, end, dialog.editTextInsertLinkDialog.text.toString(), address))
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun chooseTextFace() {
        MaterialAlertDialogBuilder(context, R.style.MaterialAlertDialogTheme)
            .setTitle(R.string.markdown_text_face)
            .setItems(TEXT_FACES) { _, index -> insert(TEXT_FACES[index].replace(Regex("[\\\\_*]"), "\\\\$0")) }
            .show()
    }

    /** Begins the next line of a list or quote like the one above it. */
    private inner class ListContinuation : TextWatcher {
        /** Where the Enter key was pressed, or -1. */
        private var place = -1

        override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) = Unit

        override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) {
            val end = start + count
            // Also a keyboard that writes the last word again brings only one letter more.
            place = if (count == before + 1 && text[end - 1] == '\n') end else -1
        }

        override fun afterTextChanged(text: Editable) {
            val cursor = place
            place = -1
            if (cursor > 0 && cursor == field.selectionStart && cursor == field.selectionEnd) {
                MarkdownEdits.continueLine(text, cursor)?.let(::apply)
            }
        }
    }

    private companion object {
        val TEXT_FACES = arrayOf("¯\\_(ツ)_/¯", "( ͡° ͜ʖ ͡°)", "ಠ_ಠ", "(╯°□°)╯︵ ┻━┻", "┬─┬ ノ( ゜-゜ノ)", "ʕ•ᴥ•ʔ", "ಥ_ಥ", "(⌐■_■)", "(づ￣ ³￣)づ",
            "ᕕ(ᐛ)ᕗ", "(ﾉ◕ヮ◕)ﾉ", "(´･ω･`)")
    }
}
