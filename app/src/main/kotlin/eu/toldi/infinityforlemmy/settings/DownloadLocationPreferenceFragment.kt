package eu.toldi.infinityforlemmy.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.Preference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import javax.inject.Inject
import javax.inject.Named

/** Where downloads go. */
class DownloadLocationPreferenceFragment : CustomFontPreferenceFragmentCompat() {
    private companion object {
        const val KEY = "key"
        const val PERMISSIONS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** The settings, and where such files go as long as the user has not chosen a folder. */
        val FOLDERS = mapOf(
            SharedPreferencesUtils.IMAGE_DOWNLOAD_LOCATION to "Pictures/Continuity",
            SharedPreferencesUtils.GIF_DOWNLOAD_LOCATION to "Pictures/Continuity",
            SharedPreferencesUtils.VIDEO_DOWNLOAD_LOCATION to "Movies/Continuity",
            SharedPreferencesUtils.NSFW_DOWNLOAD_LOCATION to "Pictures/Continuity, Movies/Continuity",
        )
    }

    @Inject
    @field:Named("default")
    lateinit var settings: SharedPreferences

    /** The setting for which the user is choosing a folder. */
    private var key: String? = null

    private val chooser = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        val key = key
        if (folder != null && key != null) {
            requireContext().contentResolver.takePersistableUriPermission(folder, PERMISSIONS)
            setFolder(key, folder)
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        (activity.application as Infinity).appComponent.inject(this)
        key = savedInstanceState?.getString(KEY)
        setPreferencesFromResource(R.xml.download_location_preferences, rootKey)
        for (key in FOLDERS.keys) {
            val preference = findPreference<Preference>(key)!!
            describe(preference)
            preference.setOnPreferenceClickListener {
                if (getFolder(key) == null) chooseFolder(key) else ask(key, preference.title)
                true
            }
        }
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putString(KEY, key)
    }

    private fun getFolder(key: String): Uri? = settings.getString(key, null)?.takeIf { it.isNotEmpty() }?.let(Uri::parse)

    private fun describe(preference: Preference) {
        // The id is that of the volume with the path on it, such as primary:Download/Memes.
        val id = getFolder(preference.key)?.let(DocumentsContract::getTreeDocumentId)
        preference.summary = id?.substringAfter(':')?.ifEmpty { id } ?: FOLDERS[preference.key]
    }

    private fun ask(key: String, title: CharSequence?) {
        val options = arrayOf(getString(R.string.choose_another_folder), getString(R.string.use_default_folder, FOLDERS[key]))
        MaterialAlertDialogBuilder(activity, R.style.MaterialAlertDialogTheme)
            .setTitle(title)
            .setItems(options) { _, option -> if (option == 0) chooseFolder(key) else setFolder(key, null) }
            .show()
    }

    private fun chooseFolder(key: String) {
        this.key = key
        try {
            chooser.launch(getFolder(key))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.no_file_picker_available, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setFolder(key: String, folder: Uri?) {
        val old = getFolder(key)
        settings.edit().putString(key, folder?.toString()).apply()
        describe(findPreference(key)!!)
        if (old != null && FOLDERS.keys.none { getFolder(it) == old }) {
            try {
                activity.contentResolver.releasePersistableUriPermission(old, PERMISSIONS)
            } catch (e: SecurityException) {
                // The app has lost it already.
            }
        }
    }
}
