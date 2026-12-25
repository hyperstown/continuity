package eu.toldi.infinityforlemmy.settings

import android.os.Bundle
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.customviews.SwipeAction
import eu.toldi.infinityforlemmy.customviews.SwipeActions

/** What pulling a post or a comment to a side does. */
class SwipeActionPreferenceFragment : CustomFontPreferenceFragmentCompat() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.swipe_action_preferences, rootKey)
        addActions(R.string.settings_category_post_title, true)
        addActions(R.string.settings_category_comment_title, false)
    }

    private fun addActions(@StringRes heading: Int, isForPosts: Boolean) {
        val settings = preferenceManager.sharedPreferences!!
        preferenceScreen.addHeading(heading)
        for (pull in SwipeActions.Pull.values()) {
            preferenceScreen.addChoice(pull.title, SwipeAction.all(isForPosts), { getString(it.getTitle(isForPosts)) },
                { pull.read(settings, isForPosts) }, { pull.save(settings, isForPosts, it) })
        }
    }
}
