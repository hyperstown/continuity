package eu.toldi.infinityforlemmy.settings

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.Preference
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.events.RecreateActivityEvent
import eu.toldi.infinityforlemmy.font.OwnFonts
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import java.io.IOException
import java.util.concurrent.Executor
import javax.inject.Inject

/** The families and sizes of the fonts, for the whole app, for titles, and for what people write. */
class FontPreferenceFragment : CustomFontPreferenceFragmentCompat() {
    private companion object {
        val CHOICES = listOf(
            SharedPreferencesUtils.FONT_FAMILY_KEY, SharedPreferencesUtils.FONT_SIZE_KEY,
            SharedPreferencesUtils.TITLE_FONT_FAMILY_KEY, SharedPreferencesUtils.TITLE_FONT_SIZE_KEY,
            SharedPreferencesUtils.CONTENT_FONT_FAMILY_KEY, SharedPreferencesUtils.CONTENT_FONT_SIZE_KEY,
        )
    }

    @Inject
    lateinit var fonts: OwnFonts
    @Inject
    lateinit var executor: Executor

    private val choosers = OwnFonts.Use.values().associateWith { use ->
        registerForActivityResult(ActivityResultContracts.GetContent()) { file -> file?.let { take(use, it) } }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        (activity.application as Infinity).appComponent.inject(this)
        setPreferencesFromResource(R.xml.font_preferences, rootKey)
        for (key in CHOICES) {
            findPreference<Preference>(key)!!.setOnPreferenceChangeListener { _, _ ->
                EventBus.getDefault().post(RecreateActivityEvent())
                true
            }
        }
        for (use in OwnFonts.Use.values()) {
            val file = findPreference<Preference>(use.nameKey)!!
            file.isVisible = fonts.isUsed(use)
            file.summary = fonts.getName(use)
            file.setOnPreferenceClickListener {
                try {
                    // Not every file picker knows the types of fonts.
                    choosers.getValue(use).launch("*/*")
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(activity, R.string.no_file_picker_available, Toast.LENGTH_SHORT).show()
                }
                true
            }
        }
    }

    private fun take(use: OwnFonts.Use, file: Uri) {
        val context = activity.applicationContext
        val main = Handler(Looper.getMainLooper())
        executor.execute {
            val problem = try {
                if (fonts.replace(use, file)) null else R.string.not_a_font
            } catch (e: IOException) {
                R.string.unable_to_copy_font_file
            }
            main.post {
                if (problem == null) {
                    EventBus.getDefault().post(RecreateActivityEvent())
                } else {
                    Toast.makeText(context, problem, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
