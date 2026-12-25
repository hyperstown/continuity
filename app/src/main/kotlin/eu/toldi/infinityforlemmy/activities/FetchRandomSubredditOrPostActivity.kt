package eu.toldi.infinityforlemmy.activities

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.widget.Toast
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.RetrofitHolder
import eu.toldi.infinityforlemmy.community.LemmyRandom
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityFetchRandomSubredditOrPostBinding
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Named

/** Is there while the app looks for a random post or community, and then opens it. */
class FetchRandomSubredditOrPostActivity : BaseActivity(), LemmyRandom.Listener {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("no_oauth") lateinit var clients: RetrofitHolder
    @Inject lateinit var theme: CustomThemeWrapper
    @Inject lateinit var executor: Executor
    private lateinit var page: ActivityFetchRandomSubredditOrPostBinding

    companion object {
        private const val EXTRA_IS_POST = "is_post"
        private const val EXTRA_IS_NSFW = "is_nsfw"

        /** @param isPost whether to open a post, or else a community */
        @JvmStatic
        fun intent(context: Context, isPost: Boolean, isNsfw: Boolean): Intent =
            Intent(context, FetchRandomSubredditOrPostActivity::class.java).putExtra(EXTRA_IS_POST, isPost).putExtra(EXTRA_IS_NSFW, isNsfw)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        page = ActivityFetchRandomSubredditOrPostBinding.inflate(layoutInflater)
        setContentView(page.root)
        applyEdgeToEdgeInsets(page.root, null, false)
        applyCustomTheme()
        LemmyRandom.fetch(clients.retrofit, intent.getBooleanExtra(EXTRA_IS_POST, false), intent.getBooleanExtra(EXTRA_IS_NSFW, false),
            executor, Handler(mainLooper), this)
    }

    override fun community(qualifiedName: String) = leaveFor(ViewSubredditDetailActivity.intent(this, qualifiedName))

    override fun post(id: Int) = leaveFor(ViewPostDetailActivity.intent(this, id, 0))

    override fun failed() = leaveFor(null)

    private fun leaveFor(screen: Intent?) {
        // The user can have left, and after the phone was turned the next instance of this screen is looking.
        if (isFinishing || isDestroyed) {
            return
        } else if (screen == null) {
            Toast.makeText(this, R.string.fetch_random_thing_failed, Toast.LENGTH_SHORT).show()
        } else {
            startActivity(screen)
        }
        finish()
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() = page.root.setBackgroundColor(theme.backgroundColor)
}
