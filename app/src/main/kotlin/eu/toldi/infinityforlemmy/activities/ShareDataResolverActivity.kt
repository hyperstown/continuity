package eu.toldi.infinityforlemmy.activities

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.IntentCompat
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.composer.PostForm

/** Begins a post with what another app shares: an address, a text, a picture or a video. */
class ShareDataResolverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = read(Intent.EXTRA_TEXT)
        val title = read(Intent.EXTRA_TITLE).ifEmpty { read(Intent.EXTRA_SUBJECT) }
        val file = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf(::isShared)
        if (text.isEmpty() && title.isEmpty() && file == null) {
            say(R.string.no_data_received)
        } else {
            try {
                startActivity(ComposePostActivity.share(this, PostForm.share(text, title), file))
            } catch (e: SecurityException) {
                // The other app has not allowed to read its file.
                say(R.string.upload_unreadable)
            }
        }
        finish()
    }

    private fun read(name: String) = intent.getCharSequenceExtra(name)?.toString().orEmpty().trim()

    /** Whether the file can come from the other app. It must not make this one publish what only this one can read. */
    private fun isShared(file: Uri) = file.scheme == ContentResolver.SCHEME_CONTENT
        && packageManager.resolveContentProvider(file.host.orEmpty(), 0)?.packageName != packageName

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
