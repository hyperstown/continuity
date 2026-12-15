package eu.toldi.infinityforlemmy.post

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.account.LemmyAccountSettings
import eu.toldi.infinityforlemmy.account.LemmyLanguage
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.services.SubmitPostService
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import java.util.concurrent.ConcurrentHashMap

/**
 * A "Language" control placed next to a composer's NSFW toggle. Until the author picks one, Lemmy chooses the
 * post's language from the author's and the community's languages.
 */
class PostLanguageChooser private constructor(private val activity: Activity, private val label: TextView,
                                              private val retrofit: Retrofit) {
    /** The chosen Lemmy language id, or null to let the instance choose. */
    var languageId: Int? = null
        private set
    private var languageName: String? = null

    private fun render() {
        label.text = activity.getString(R.string.post_language, languageName ?: activity.getString(R.string.post_language_automatic))
    }

    private fun choose() {
        val known = cache[retrofit.baseUrl().toString()]
        if (known != null) {
            show(known)
            return
        }
        label.isEnabled = false
        retrofit.create(LemmyAPI::class.java).getSiteInfo(null).enqueue(object : Callback<String> {
            override fun onResponse(call: Call<String>, response: Response<String>) {
                label.isEnabled = true
                val languages = runCatching { LemmyAccountSettings.languages(JSONObject(response.body()!!)) }.getOrNull()
                if (languages.isNullOrEmpty()) {
                    response.errorBody()?.close()
                    Toast.makeText(activity, R.string.post_language_unavailable, Toast.LENGTH_SHORT).show()
                    return
                }
                cache[retrofit.baseUrl().toString()] = languages
                if (!activity.isFinishing) show(languages)
            }

            override fun onFailure(call: Call<String>, t: Throwable) {
                label.isEnabled = true
                Toast.makeText(activity, R.string.post_language_unavailable, Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun show(languages: List<LemmyLanguage>) {
        val names = listOf(activity.getString(R.string.post_language_automatic)) + languages.map(LemmyLanguage::name)
        val selected = languageId?.let { id -> languages.indexOfFirst { it.id == id } + 1 } ?: 0
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.post_language_title)
            .setSingleChoiceItems(names.toTypedArray(), selected) { dialog, which ->
                if (which == 0) {
                    languageId = null
                    languageName = null
                } else {
                    languageId = languages[which - 1].id
                    languageName = languages[which - 1].name
                }
                render()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun save(outState: Bundle) {
        languageId?.let { outState.putInt(STATE_ID, it) }
        outState.putString(STATE_NAME, languageName)
    }

    /** Adds the chosen language to a SubmitPostService intent. */
    fun putExtra(intent: Intent) {
        languageId?.let { intent.putExtra(SubmitPostService.EXTRA_LANGUAGE_ID, it) }
    }

    companion object {
        private const val STATE_ID = "post_language_id"
        private const val STATE_NAME = "post_language_name"
        private val cache = ConcurrentHashMap<String, List<LemmyLanguage>>()

        /** Places the control after [nextTo] in its row. */
        @JvmStatic
        fun attach(activity: Activity, nextTo: View, retrofit: Retrofit, savedInstanceState: Bundle?, textColor: Int): PostLanguageChooser {
            val density = activity.resources.displayMetrics.density
            val label = TextView(activity).apply {
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, (nextTo as? TextView)?.textSize ?: (16 * density))
                val padding = (4 * density).toInt()
                setPadding(padding * 2, padding, padding * 2, padding)
                minHeight = (48 * density).toInt()
                gravity = android.view.Gravity.CENTER_VERTICAL
                val outValue = TypedValue()
                activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                setBackgroundResource(outValue.resourceId)
                (nextTo as? TextView)?.typeface?.let { typeface = it }
            }
            val row = nextTo.parent as ViewGroup
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            params.gravity = android.view.Gravity.CENTER_VERTICAL
            row.addView(label, row.indexOfChild(nextTo) + 1, params)
            val chooser = PostLanguageChooser(activity, label, retrofit)
            if (savedInstanceState != null && savedInstanceState.containsKey(STATE_ID)) {
                chooser.languageId = savedInstanceState.getInt(STATE_ID)
                chooser.languageName = savedInstanceState.getString(STATE_NAME)
            }
            chooser.render()
            label.setOnClickListener { chooser.choose() }
            return chooser
        }
    }
}
