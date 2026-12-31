package eu.toldi.infinityforlemmy.activities

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.text.method.ScrollingMovementMethod
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.switchMap
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.exoplayer2.Player
import com.google.android.material.button.MaterialButton
import eu.toldi.infinityforlemmy.Infinity
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.bottomsheetfragments.PlaybackSpeedBottomSheetFragment
import eu.toldi.infinityforlemmy.bottomsheetfragments.WallpaperBottomSheetFragment
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper
import eu.toldi.infinityforlemmy.customviews.SwipeAwayFrame
import eu.toldi.infinityforlemmy.databinding.ActivityMediaBinding
import eu.toldi.infinityforlemmy.fragments.MediaPageFragment
import eu.toldi.infinityforlemmy.markdown.TitleMarkdown
import eu.toldi.infinityforlemmy.media.Downloads
import eu.toldi.infinityforlemmy.media.Media
import eu.toldi.infinityforlemmy.media.MediaLink
import eu.toldi.infinityforlemmy.media.MediaModel
import eu.toldi.infinityforlemmy.media.PictureActions
import eu.toldi.infinityforlemmy.media.VideoModel
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.post.PostActions
import eu.toldi.infinityforlemmy.post.PostSettings
import eu.toldi.infinityforlemmy.post.row.PostButtons
import eu.toldi.infinityforlemmy.post.row.PostLook
import eu.toldi.infinityforlemmy.utils.MediaKind
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import eu.toldi.infinityforlemmy.utils.Utils
import javax.inject.Inject
import javax.inject.Named

/** Shows pictures, animations and videos on the whole screen, with what can be done with them and with their post. */
class MediaActivity : BaseActivity(), SwipeAwayFrame.Listener {
    companion object {
        /** Whether the screen below is that of the post. */
        private const val IS_ABOVE_POST = "is_above_post"
        /** The address of the page that the media are from. Their own addresses do not last. */
        private const val LINK = "link"
        /** Whether there are more media than those that the screen got. */
        private const val IS_EXCERPT = "is_excerpt"
        private const val CAPTION_LINES = 3
        private const val HIDING_DELAY_MILLIS = 5000

        /**
         * @param page which of the post's pictures to start with, counted from 0
         * @param position where to start in its video, in milliseconds
         * @param isAbovePost whether the user comes from the post's own screen
         */
        fun intent(context: Context, post: Post, page: Int, position: Long, isAbovePost: Boolean): Intent =
            Intent(context, MediaActivity::class.java)
                .putExtra(MediaModel.POST, post)
                .putExtra(MediaModel.TITLE, post.title)
                .putExtra(MediaModel.PAGE, page)
                .putExtra(MediaModel.POSITION, position)
                .putExtra(MediaModel.IS_NSFW, post.isNSFW)
                .putExtra(LINK, if (post.videoPage == null) null else post.url)
                .putExtra(IS_ABOVE_POST, isAbovePost)

        @JvmStatic
        fun intent(context: Context, media: Media, title: String): Intent = intent(context, listOf(media), 0, title)

        /**
         * @param page which of the media to start with, counted from 0
         * @param isExcerpt whether they are only a part of all, so that their number means nothing
         */
        fun intent(context: Context, media: List<Media>, page: Int, title: String, isExcerpt: Boolean = false): Intent =
            Intent(context, MediaActivity::class.java)
                .putParcelableArrayListExtra(MediaModel.MEDIA, ArrayList(media))
                .putExtra(MediaModel.PAGE, page)
                .putExtra(MediaModel.TITLE, title)
                .putExtra(IS_EXCERPT, isExcerpt)

        /** @param address that of the link */
        @JvmStatic
        fun intent(context: Context, link: MediaLink, address: String, isNsfw: Boolean): Intent = when (link) {
            is MediaLink.File -> intent(context, link.media, link.media.fileName).putExtra(MediaModel.IS_NSFW, isNsfw)
            is MediaLink.Page -> Intent(context, MediaActivity::class.java)
                .putExtra(MediaModel.WEB_PAGE, link)
                .putExtra(MediaModel.IS_NSFW, isNsfw || link.website == MediaLink.Website.REDGIFS)
                .putExtra(LINK, address)
        }
    }

    @Inject @field:Named("default") lateinit var settings: SharedPreferences
    @Inject @field:Named("nsfw_and_spoiler") lateinit var nsfwSettings: SharedPreferences
    @Inject @field:Named("post_history") lateinit var history: SharedPreferences
    @Inject @field:Named("current_account") lateinit var currentAccount: SharedPreferences
    @Inject lateinit var theme: CustomThemeWrapper

    private lateinit var model: MediaModel
    private lateinit var views: ActivityMediaBinding
    private lateinit var systemBars: WindowInsetsControllerCompat
    private var cutout = Insets.NONE
    /** What the system's bars and the cutout cover. */
    private var covered = Insets.NONE
    /** Null if the media do not belong to a post. */
    private var buttons: PostButtons? = null
    private val actions by lazy { PictureActions(this) }
    private val hiding = Runnable { if (views.mediaToolbar.isOverflowMenuShowing) hideLater() else model.areBarsShown.value = false }

    private val media: Media? get() = model.media.value?.getOrNull(model.page.value ?: 0)
    private val page get() = supportFragmentManager.findFragmentByTag("f" + views.mediaPages.currentItem) as? MediaPageFragment

    private val askForStorage = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) download() else Toast.makeText(this, R.string.no_storage_permission, Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        (application as Infinity).appComponent.inject(this)
        super.onCreate(savedInstanceState)
        model = MediaModel.of(this)
        views = ActivityMediaBinding.inflate(layoutInflater)
        setContentView(views.root)
        applyCustomTheme()
        // What is behind this screen shows as soon as the user swipes it away.
        views.root.background = ColorDrawable(Color.BLACK)
        volumeControlStream = AudioManager.STREAM_MUSIC
        drawBehindSystemBars()
        showToolbar()
        showPost()
        views.mediaSwipe.listener = this
        views.mediaFailure.setOnClickListener { model.lookUp() }
        views.mediaPages.offscreenPageLimit = 1
        views.mediaPages.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                model.page.value = position
            }
        })
        views.mediaCaption.setOnClickListener { setCaptionOpen(views.mediaCaption.ellipsize != null) }
        views.mediaCaption.setOnLongClickListener {
            copyText(views.mediaCaption.text.toString())
            true
        }
        if (model.areBarsShown.value == null) {
            model.areBarsShown.value = settings.getBoolean(SharedPreferencesUtils.SHOW_MEDIA_BARS_AT_FIRST, true)
        }
        model.media.observe(this) { showPages(it?.size ?: 0) }
        model.failure.observe(this) { showState() }
        model.page.observe(this) { showPageDetails() }
        model.title.observe(this) { title = TitleMarkdown.read(it.orEmpty(), this) }
        model.areBarsShown.observe(this, ::showBars)
        showVideoControls()
    }

    override fun getDefaultSharedPreferences(): SharedPreferences = settings

    override fun getCustomThemeWrapper(): CustomThemeWrapper = theme

    /** The colours are the same with all themes. */
    override fun applyCustomTheme() {
        typeface?.let {
            views.mediaFailure.typeface = it
            Utils.setFontToAllTextViews(views.mediaControls, it)
        }
        contentTypeface?.let(views.mediaCaption::setTypeface)
    }

    override fun isImmersiveInterface() = true

    // The window

    private fun drawBehindSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.setDecorFitsSystemWindows(window, false)
        systemBars = WindowCompat.getInsetsController(window, views.root)
        systemBars.isAppearanceLightStatusBars = false
        systemBars.isAppearanceLightNavigationBars = false
        systemBars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ViewCompat.setOnApplyWindowInsetsListener(views.root) { _, insets ->
            cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            // Nothing moves while the system's bars come and go.
            covered = Insets.max(cutout, insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()))
            keepClearOfSystemBars()
            insets
        }
    }

    private fun keepClearOfSystemBars() {
        val ignoresNavigationBar = model.video.value != null && settings.getBoolean(SharedPreferencesUtils.VIDEO_PLAYER_IGNORE_NAV_BAR, false)
        val bottom = if (ignoresNavigationBar) cutout else covered
        views.mediaTop.setPadding(covered.left, covered.top, covered.right, 0)
        views.mediaBottom.setPadding(bottom.left, 0, bottom.right, bottom.bottom)
    }

    /** Whether the user moves the finger up or down to close the screen. */
    override fun canSwipe() = settings.getBoolean(SharedPreferencesUtils.SWIPE_VERTICALLY_TO_GO_BACK_FROM_MEDIA, true) && page?.isZoomed != true

    override fun onMoved(distance: Float) {
        views.root.background.alpha = (255 * (1 - distance)).toInt()
        views.mediaBars.alpha = (1 - 4 * distance).coerceAtLeast(0f)
    }

    override fun onSwipedAway() {
        finish()
        overridePendingTransition(0, 0)
    }

    override fun finish() {
        // Otherwise the sound goes on until the screen is gone.
        model.video.value?.stop()
        super.finish()
    }

    // The bars

    private fun showBars(areShown: Boolean) {
        val bars = views.mediaBars
        if (areShown) {
            systemBars.show(WindowInsetsCompat.Type.systemBars())
            if (!bars.isVisible) {
                bars.alpha = 0f
                bars.isVisible = true
            }
            bars.animate().alpha(1f).setDuration(200).withEndAction(null)
        } else {
            systemBars.hide(WindowInsetsCompat.Type.systemBars())
            bars.animate().alpha(0f).setDuration(200).withEndAction { bars.isVisible = false }
        }
        hideLater()
    }

    /** While a video plays, nothing covers it for long. */
    private fun hideLater() {
        views.root.removeCallbacks(hiding)
        if (model.areBarsShown.value == true && model.video.value?.isPlaying?.value == true) {
            val delay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager)
                    .getRecommendedTimeoutMillis(HIDING_DELAY_MILLIS, AccessibilityManager.FLAG_CONTENT_CONTROLS)
            } else {
                HIDING_DELAY_MILLIS
            }
            views.root.postDelayed(hiding, delay.toLong())
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        views.root.removeCallbacks(hiding)
        val isHandled = super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            hideLater()
        }
        return isHandled
    }

    private fun showToolbar() {
        if (settings.getBoolean(SharedPreferencesUtils.USE_BOTTOM_TOOLBAR_IN_MEDIA_VIEWER, false)) {
            views.mediaTop.removeView(views.mediaToolbar)
            views.mediaTop.isVisible = false
            views.mediaBottom.addView(views.mediaToolbar)
        }
        setSupportActionBar(views.mediaToolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        // The title has no style of its own, so it gets the font as soon as it is there.
        typeface?.let { font -> views.mediaToolbar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> Utils.setFontToAllTextViews(views.mediaToolbar, font) } }
    }

    private fun setCaptionOpen(isOpen: Boolean) {
        val caption = views.mediaCaption
        caption.ellipsize = if (isOpen) null else TextUtils.TruncateAt.END
        caption.maxLines = if (isOpen) 5 * CAPTION_LINES else CAPTION_LINES
        caption.movementMethod = if (isOpen) ScrollingMovementMethod.getInstance() else null
        caption.scrollTo(0, 0)
        // A movement method can take this away.
        caption.isClickable = true
        caption.isLongClickable = true
    }

    // What is shown

    private fun showPages(count: Int) {
        showState()
        val pages = views.mediaPages.adapter
        if (count == 0) {
            return
        } else if (pages == null) {
            views.mediaPages.adapter = object : FragmentStateAdapter(this) {
                override fun getItemCount() = model.media.value?.size ?: 0

                override fun createFragment(position: Int) = MediaPageFragment.create(position, model.media.value!![position].kind)
            }
            views.mediaPages.setCurrentItem(model.page.value ?: 0, false)
        } else {
            // An album may have changed since it was looked up the first time.
            pages.notifyDataSetChanged()
        }
        showPageDetails()
    }

    private fun showState() {
        val hasMedia = model.media.value != null
        val failure = model.failure.value
        views.mediaProgress.isVisible = !hasMedia && failure == null
        views.mediaFailure.isVisible = !hasMedia && failure != null
        views.mediaFailure.text = failure?.let { getString(R.string.media_lookup_failed, it.describe(this)) }
    }

    /** What the bars tell about the medium in front. */
    private fun showPageDetails() {
        val media = media
        val count = model.media.value?.size ?: 0
        val isCounted = count > 1 && !intent.getBooleanExtra(IS_EXCERPT, false)
        views.mediaToolbar.subtitle = if (isCounted) getString(R.string.image_index_in_gallery, (model.page.value ?: 0) + 1, count) else null
        val caption = media?.caption.orEmpty()
        views.mediaCaption.text = caption
        views.mediaCaption.isVisible = caption.isNotEmpty() && !settings.getBoolean(SharedPreferencesUtils.HIDE_MEDIA_CAPTIONS, false)
        setCaptionOpen(false)
        invalidateOptionsMenu()
    }

    private fun showPost() {
        views.mediaPost.root.isVisible = model.post.value != null
        if (model.post.value == null) {
            return
        }
        val account = currentAccount.getString(SharedPreferencesUtils.ACCOUNT_QUALIFIED_NAME, null)
        val postSettings = PostSettings.forViewer(this, account, settings, nsfwSettings, history, currentAccount)
        val buttons = PostButtons(views.mediaPost.root, PostLook(this), Color.WHITE, postSettings, PostActions(this) { views.root }, ::openComments)
        this.buttons = buttons
        model.post.observe(this) { it?.let(buttons::bind) }
    }

    private fun openComments(post: Post) {
        if (!intent.getBooleanExtra(IS_ABOVE_POST, false)) {
            startActivity(ViewPostDetailActivity.intent(this, post))
        }
        finish()
    }

    // Videos

    private fun showVideoControls() {
        val mute = views.mediaControls.findViewById<MaterialButton>(R.id.media_mute)
        mute.setOnClickListener { model.video.value?.toggleSound() }
        model.video.observe(this) { video ->
            views.mediaControls.player = video?.player
            if (video == null) views.mediaControls.hide() else views.mediaControls.show()
            keepClearOfSystemBars()
            invalidateOptionsMenu()
            hideLater()
        }
        model.video.switchMap { it?.isMuted }.observe(this) { isMuted ->
            mute.isVisible = isMuted != null
            mute.setIconResource(if (isMuted == true) R.drawable.ic_mute_24dp else R.drawable.ic_unmute_24dp)
            mute.contentDescription = getString(if (isMuted == true) R.string.unmute else R.string.mute)
        }
        model.video.switchMap { it?.isPlaying }.observe(this) {
            val player = model.video.value?.player
            if (player != null && (!player.playWhenReady || player.playbackState == Player.STATE_ENDED)) {
                model.areBarsShown.value = true
            }
            hideLater()
        }
        model.video.switchMap { it?.shape }.observe(this, ::turnFor)
    }

    /** Lets a wide video fill the screen, if the user wants that. */
    private fun turnFor(shape: Float) {
        // These versions of Android do not let a screen decide that if something behind it can be seen.
        val isAllowed = Build.VERSION.SDK_INT !in Build.VERSION_CODES.O..Build.VERSION_CODES.O_MR1
        if (isAllowed && shape > 1 && requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            && resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
            && settings.getBoolean(SharedPreferencesUtils.VIDEO_PLAYER_AUTOMATIC_LANDSCAPE_ORIENTATION, false)
        ) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    /** Once the user holds the device like the video, turning it back works again. */
    private val turning by lazy {
        object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                val isTurnedByUser = Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                if (isTurnedByUser && (orientation in 80..100 || orientation in 260..280)) {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
                    disable()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
            turning.enable()
        }
    }

    override fun onStop() {
        super.onStop()
        turning.disable()
    }

    // The menu

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.media, menu)
        val media = media
        val isPicture = media != null && media.kind != MediaKind.VIDEO
        menu.findItem(R.id.action_download).isVisible = media != null
        // The post's buttons have one that looks the same.
        menu.findItem(R.id.action_share_media)
            .setShowAsActionFlags(if (buttons == null) MenuItem.SHOW_AS_ACTION_IF_ROOM else MenuItem.SHOW_AS_ACTION_NEVER)
            .setTitle(if (isPicture) R.string.share_picture else R.string.share_link)
        menu.findItem(R.id.action_copy_picture).isVisible = isPicture
        menu.findItem(R.id.action_set_wallpaper).isVisible = media?.kind == MediaKind.IMAGE && actions.canSetWallpaper()
        menu.findItem(R.id.action_playback_speed).isVisible = model.video.value != null
        for (i in 0 until menu.size()) {
            Utils.setTitleWithCustomFontToMenuItem(typeface, menu.getItem(i), null)
        }
        return true
    }

    /** What to give to other apps. */
    private fun getLink() = intent.getStringExtra(LINK) ?: media?.address

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val media = media
        when (item.itemId) {
            android.R.id.home -> finish()
            R.id.action_download -> {
                if (media != null && Downloads.needsPermission(this, settings, media, model.isNsfw)) {
                    askForStorage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    download()
                }
            }
            R.id.action_share_media -> if (media != null && media.kind != MediaKind.VIDEO) actions.share(media) else getLink()?.let(::shareText)
            R.id.action_copy_picture -> media?.let(actions::copy)
            R.id.action_copy_link -> getLink()?.let(::copyText)
            R.id.action_open_in_browser -> getLink()?.let { startActivity(LinkResolverActivity.browserIntent(this, it)) }
            R.id.action_set_wallpaper -> media?.let {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) WallpaperBottomSheetFragment().show(supportFragmentManager, null) else setWallpaper(0)
            }
            R.id.action_playback_speed -> PlaybackSpeedBottomSheetFragment().show(supportFragmentManager, null)
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun download() {
        media?.let { Downloads.start(this, it, model.post.value?.communityInfo?.name, model.isNsfw) }
    }

    /** @param screens those of [android.app.WallpaperManager] that get it */
    fun setWallpaper(screens: Int) {
        media?.let { actions.setAsWallpaper(it, screens) }
    }

    val video: VideoModel? get() = model.video.value

}
