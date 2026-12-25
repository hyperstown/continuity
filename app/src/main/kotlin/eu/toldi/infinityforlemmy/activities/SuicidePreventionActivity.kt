package eu.toldi.infinityforlemmy.activities

import android.content.SharedPreferences
import android.os.Bundle
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivitySuicidePreventionBinding
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named

/** Has a few kind words for someone who searches for suicide. The result is RESULT_OK if they want to go on. */
class SuicidePreventionActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper
    private lateinit var page: ActivitySuicidePreventionBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        page = ActivitySuicidePreventionBinding.inflate(layoutInflater)
        setContentView(page.root)
        applyEdgeToEdgeInsets(page.root, null, false)
        applyCustomTheme()
        page.goOn.setOnClickListener {
            if (page.doNotShowAgain.isChecked) {
                settings.edit().putBoolean(SharedPreferencesUtils.SHOW_SUICIDE_PREVENTION_ACTIVITY, false).apply()
            }
            setResult(RESULT_OK)
            finish()
        }
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        page.root.setBackgroundColor(theme.backgroundColor)
        page.quote.setTextColor(theme.primaryTextColor)
        page.doNotShowAgain.setTextColor(theme.primaryTextColor)
        applyButtonTheme(page.goOn)
        typeface?.let { Utils.setFontToAllTextViews(page.root, it) }
    }
}
