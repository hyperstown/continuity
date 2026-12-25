package eu.toldi.infinityforlemmy.activities

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.InflateException
import android.view.Menu
import android.view.MenuItem
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.databinding.ActivityWebViewBinding
import eu.toldi.infinityforlemmy.utils.ProxySettings
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import java.net.Proxy
import javax.inject.Inject
import javax.inject.Named

/** Shows web pages in the app, for those who have chosen that in the settings. */
class WebViewActivity : BaseActivity() {
    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private lateinit var binding: ActivityWebViewBinding
    private val address get() = binding.page.url ?: intent.dataString.orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        try {
            binding = ActivityWebViewBinding.inflate(layoutInflater)
        } catch (e: InflateException) {
            // The system's WebView is an app of its own, which can be missing or on its way to a new version.
            leaveWith(R.string.no_system_webview_error)
            return
        }
        setContentView(binding.root)
        applyEdgeToEdgeInsets(binding.root, binding.toolbar, true)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        applyCustomTheme()
        showWebsite(address)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = if (binding.page.canGoBack()) binding.page.goBack() else finish()
        })

        binding.page.isAnonymous = currentAccount.getString(SharedPreferencesUtils.ACCESS_TOKEN, null) == null
        binding.page.webViewClient = Navigation()
        binding.page.webChromeClient = Progress()
        binding.page.setDownloadListener { link, _, _, _, _ -> openInOtherBrowser(link) }
        binding.page.settings.apply {
            @Suppress("SetJavaScriptEnabled")
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }
        useProxy {
            if (savedInstanceState?.let(binding.page::restoreState) == null) {
                binding.page.loadUrl(address)
            }
        }
    }

    /** Pages take the same way as everything else that the app loads. */
    private fun useProxy(onReady: () -> Unit) {
        val proxy = ProxySettings.proxy(ProxySettings.preferences(this))
        if (proxy == null) {
            onReady()
            return
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            leaveWith(R.string.web_view_without_proxy)
            return
        }
        val rules = ProxyConfig.Builder()
        if (proxy.type() == Proxy.Type.DIRECT) {
            rules.addDirect()
        } else {
            rules.addProxyRule(ProxySettings.address(proxy)).removeImplicitRules()
        }
        ProxyController.getInstance().setProxyOverride(rules.build(), ContextCompat.getMainExecutor(this)) {
            if (!isDestroyed) {
                onReady()
            }
        }
    }

    private fun leaveWith(message: Int) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
        finish()
    }

    /** A page can give itself any title, so the name of the website is always there, too. */
    private fun showWebsite(link: String, name: String? = null) {
        val host = Uri.parse(link).host ?: link
        title = if (name.isNullOrBlank()) host else name
        supportActionBar?.subtitle = host
    }

    private fun openInOtherBrowser(link: String) {
        if (!LinkResolverActivity.openInBrowser(this, Uri.parse(link))) {
            Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show()
        }
    }

    private inner class Navigation : WebViewClient() {
        override fun onPageStarted(page: WebView, link: String, icon: Bitmap?) = showWebsite(link)

        override fun onPageFinished(page: WebView, link: String) = showWebsite(link, page.title)

        /** For Android 7 and newer. What nobody has tapped, such as an advertisement, cannot open other apps. */
        override fun shouldOverrideUrlLoading(page: WebView, request: WebResourceRequest) = isForOtherApp(request.url, request.hasGesture())

        @Deprecated("Only for Android 6")
        override fun shouldOverrideUrlLoading(page: WebView, link: String) = isForOtherApp(Uri.parse(link), true)

        /** Mail addresses, Matrix rooms and the like. */
        private fun isForOtherApp(link: Uri, isWanted: Boolean): Boolean {
            if (URLUtil.isNetworkUrl(link.toString())) {
                return false
            }
            if (isWanted) {
                startActivity(Intent(this@WebViewActivity, LinkResolverActivity::class.java).setData(link))
            }
            return true
        }
    }

    private inner class Progress : WebChromeClient() {
        override fun onProgressChanged(page: WebView, percent: Int) {
            binding.progress.progress = percent
            binding.progress.isVisible = percent < 100
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        binding.page.saveState(outState)
    }

    override fun onResume() {
        super.onResume()
        binding.page.onResume()
    }

    override fun onPause() {
        binding.page.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (::binding.isInitialized) {
            binding.pageFrame.removeView(binding.page)
            binding.page.destroy()
        }
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.web_view_activity, menu)
        applyMenuItemTheme(menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            R.id.action_refresh_web_view_activity -> binding.page.reload()
            R.id.action_share_link_web_view_activity -> shareText(address)
            R.id.action_copy_link_web_view_activity -> copyText(address)
            R.id.action_open_external_browser_web_view_activity -> openInOtherBrowser(address)
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    override fun applyCustomTheme() {
        binding.root.setBackgroundColor(theme.backgroundColor)
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(binding.appbar, null, binding.toolbar)
        binding.toolbar.navigationIcon = Utils.getTintedDrawable(this, R.drawable.ic_close_24dp, theme.toolbarPrimaryTextAndIconColor)
        binding.progress.setIndicatorColor(theme.colorAccent)
    }
}
