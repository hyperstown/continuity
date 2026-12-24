package eu.toldi.infinityforlemmy.settings

import android.content.SharedPreferences
import android.os.Bundle
import androidx.preference.SwitchPreference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.customviews.CustomFontSwitchPreference
import eu.toldi.infinityforlemmy.events.ChangeNSFWBlurEvent
import eu.toldi.infinityforlemmy.events.ChangeNSFWEvent
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import org.greenrobot.eventbus.EventBus
import javax.inject.Inject
import javax.inject.Named

/** Whether to show what is not safe for work, and how. Every account has settings of its own, and so has the app without one. */
class NsfwPreferenceFragment : CustomFontPreferenceFragmentCompat() {
    @Inject
    @field:Named("default")
    lateinit var settings: SharedPreferences

    @Inject
    @field:Named("current_account")
    lateinit var currentAccount: SharedPreferences

    private val isForbidden get() = settings.getBoolean(SharedPreferencesUtils.DISABLE_NSFW_FOREVER, false)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        (requireActivity().application as Infinity).appComponent.inject(this)
        preferenceManager.sharedPreferencesName = SharedPreferencesUtils.NSFW_AND_SPOILER_SHARED_PREFERENCES_FILE
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
        val account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null).orEmpty()

        val allowed = preferenceScreen.addSwitch(R.string.settings_enable_nsfw_title, account + SharedPreferencesUtils.NSFW_BASE, false) {
            EventBus.getDefault().post(ChangeNSFWEvent(it))
        }
        allowed.setIcon(R.drawable.ic_nsfw_on_24dp)
        allowed.isEnabled = !isForbidden

        lateinit var blurred: SwitchPreference
        lateinit var clearInNsfwCommunities: SwitchPreference
        val onBlurringChanged = { _: Boolean ->
            EventBus.getDefault().post(ChangeNSFWBlurEvent(blurred.isChecked, clearInNsfwCommunities.isChecked))
        }
        blurred = preferenceScreen.addSwitch(
            R.string.settings_blur_nsfw_title, account + SharedPreferencesUtils.BLUR_NSFW_BASE, true, onBlurringChanged)
        clearInNsfwCommunities = preferenceScreen.addSwitch(R.string.settings_do_not_blur_nsfw_in_nsfw_communities_title,
            account + SharedPreferencesUtils.DO_NOT_BLUR_NSFW_IN_NSFW_SUBREDDITS, false, onBlurringChanged)
        clearInNsfwCommunities.dependency = blurred.key

        preferenceScreen.addHeading(R.string.settings_nsfw_and_spoiler_dangerous_group_title)
        addForbidding(allowed)
    }

    /** Adds the switch that no account can undo. */
    private fun addForbidding(allowed: SwitchPreference) {
        val forbidding = CustomFontSwitchPreference(requireContext())
        forbidding.isPersistent = false
        forbidding.setTitle(R.string.settings_disable_nsfw_forever_title)
        forbidding.isChecked = isForbidden
        forbidding.isEnabled = !isForbidden
        forbidding.setOnPreferenceChangeListener { _, _ ->
            MaterialAlertDialogBuilder(requireContext(), R.style.MaterialAlertDialogTheme)
                .setTitle(R.string.warning)
                .setMessage(R.string.disable_nsfw_forever_message)
                .setPositiveButton(R.string.yes) { _, _ ->
                    settings.edit().putBoolean(SharedPreferencesUtils.DISABLE_NSFW_FOREVER, true).apply()
                    forbidding.isEnabled = false
                    allowed.isEnabled = false
                    EventBus.getDefault().post(ChangeNSFWEvent(false))
                }
                .setNegativeButton(R.string.no, null)
                // A tap on the switch itself has already moved it.
                .setOnDismissListener { forbidding.isChecked = isForbidden }
                .show()
            false
        }
        preferenceScreen.addPreference(forbidding)
    }
}
