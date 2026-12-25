package eu.toldi.infinityforlemmy.activities

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityLockScreenBinding
import eu.toldi.infinityforlemmy.utils.DeviceLock
import javax.inject.Inject
import javax.inject.Named

/** Hides the app until its user has unlocked it. */
class LockScreenActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    private lateinit var page: ActivityLockScreenBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        setImmersiveModeNotApplicableBelowAndroid16()
        super.onCreate(savedInstanceState)
        page = ActivityLockScreenBinding.inflate(layoutInflater)
        setContentView(page.root)
        applyEdgeToEdgeInsets(page.root, null, false)
        applyCustomTheme()
        // Only the lock closes this screen.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        page.unlock.setOnClickListener { unlock() }
        unlock()
    }

    private fun unlock() {
        if (DeviceLock.isSet(this)) {
            DeviceLock.ask(this, R.string.unlock, ::finish, null)
        } else {
            finish()
        }
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        page.root.setBackgroundColor(theme.backgroundColor)
        page.explanation.setTextColor(theme.primaryTextColor)
        applyButtonTheme(page.unlock)
        typeface?.let {
            page.explanation.typeface = it
            page.unlock.typeface = it
        }
    }
}
