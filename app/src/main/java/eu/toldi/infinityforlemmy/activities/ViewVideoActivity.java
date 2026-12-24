package eu.toldi.infinityforlemmy.activities;

import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY;
import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO;
import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuItem;
import android.view.OrientationEventListener;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.PlaybackParameters;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.Tracks;
import com.google.android.exoplayer2.source.ProgressiveMediaSource;
import com.google.android.exoplayer2.ui.PlayerControlView;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource;
import com.google.android.exoplayer2.upstream.cache.CacheDataSource;
import com.google.android.exoplayer2.upstream.cache.SimpleCache;
import com.google.android.exoplayer2.video.VideoSize;
import com.google.android.material.bottomappbar.BottomAppBar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;
import com.otaliastudios.zoom.ZoomEngine;
import com.otaliastudios.zoom.ZoomSurfaceView;

import javax.inject.Inject;
import javax.inject.Named;

import app.futured.hauler.DragDirection;
import app.futured.hauler.HaulerView;
import app.futured.hauler.LockableNestedScrollView;
import butterknife.BindView;
import butterknife.ButterKnife;
import eu.toldi.infinityforlemmy.CustomFontReceiver;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.bottomsheetfragments.PlaybackSpeedBottomSheetFragment;
import eu.toldi.infinityforlemmy.font.ContentFontFamily;
import eu.toldi.infinityforlemmy.font.ContentFontStyle;
import eu.toldi.infinityforlemmy.font.FontFamily;
import eu.toldi.infinityforlemmy.font.FontStyle;
import eu.toldi.infinityforlemmy.font.TitleFontFamily;
import eu.toldi.infinityforlemmy.font.TitleFontStyle;
import eu.toldi.infinityforlemmy.post.Post;
import eu.toldi.infinityforlemmy.post.VideoLookup;
import eu.toldi.infinityforlemmy.services.DownloadMediaService;
import eu.toldi.infinityforlemmy.utils.APIUtils;
import eu.toldi.infinityforlemmy.utils.DownloadFileName;
import eu.toldi.infinityforlemmy.utils.NavigationBarMargins;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;

public class ViewVideoActivity extends AppCompatActivity implements CustomFontReceiver {

    public static final int PLAYBACK_SPEED_25 = 25;
    public static final int PLAYBACK_SPEED_50 = 50;
    public static final int PLAYBACK_SPEED_75 = 75;
    public static final int PLAYBACK_SPEED_NORMAL = 100;
    public static final int PLAYBACK_SPEED_125 = 125;
    public static final int PLAYBACK_SPEED_150 = 150;
    public static final int PLAYBACK_SPEED_175 = 175;
    public static final int PLAYBACK_SPEED_200 = 200;
    public static final String EXTRA_POST = "EP";
    /** Where to start, in milliseconds. */
    public static final String EXTRA_PROGRESS_SECONDS = "EPS";
    public static final String EXTRA_VIDEO_TYPE = "EVT";
    public static final String EXTRA_REDGIFS_ID = "ERI";
    public static final String EXTRA_STREAMABLE_SHORT_CODE = "ESSC";
    public static final String EXTRA_IS_NSFW = "EIN";
    public static final int VIDEO_TYPE_IMGUR = 7;
    public static final int VIDEO_TYPE_STREAMABLE = 5;
    public static final int VIDEO_TYPE_DIRECT = 3;
    public static final int VIDEO_TYPE_REDGIFS = 2;
    private static final int PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE = 0;

    private static final String IS_MUTE_STATE = "IMS";
    private static final String VIDEO_URI_STATE = "VUS";
    private static final String POSITION_STATE = "PS";
    private static final String PLAYBACK_SPEED_STATE = "PSS";

    @BindView(R.id.hauler_view_view_video_activity)
    HaulerView haulerView;
    @BindView(R.id.coordinator_layout_view_video_activity)
    CoordinatorLayout coordinatorLayout;
    @BindView(R.id.progress_bar_view_video_activity)
    ProgressBar progressBar;
    @BindView(R.id.mute_exo_playback_control_view)
    MaterialButton muteButton;
    @BindView(R.id.bottom_navigation_exo_playback_control_view)
    BottomAppBar bottomAppBar;
    @BindView(R.id.title_text_view_exo_playback_control_view)
    TextView titleTextView;
    @BindView(R.id.back_button_exo_playback_control_view)
    MaterialButton backButton;
    @BindView(R.id.download_image_view_exo_playback_control_view)
    MaterialButton downloadButton;
    @BindView(R.id.playback_speed_image_view_exo_playback_control_view)
    MaterialButton playbackSpeedButton;
    @BindView(R.id.lockable_nested_scroll_view_view_video_activity)
    LockableNestedScrollView nestedScrollView;

    public Typeface typeface;

    /** Null until it is known. */
    @Nullable
    private Uri mVideoUri;
    private ExoPlayer player;

    private String subredditName;
    private boolean wasPlaying;
    private boolean isDownloading = false;
    private boolean isMute = false;
    private boolean isNSFW;
    private long resumePosition = -1;
    private int videoType;
    private Integer originalOrientation;
    private int playbackSpeed = 100;

    @Inject
    @Named("default")
    SharedPreferences mSharedPreferences;

    @Inject
    SimpleCache mSimpleCache;

    @Inject
    VideoLookup videos;

    /** Opens a post's video in the full-screen player and tells it what kind of video that is. */
    public static Intent createIntent(@NonNull Context context, @NonNull Post post) {
        Intent intent = new Intent(context, ViewVideoActivity.class);
        if (!VideoLookup.isNeededFor(post)) {
            intent.setData(Uri.parse(post.getVideoUrl()));
        }
        if (post.isRedgifs()) {
            intent.putExtra(EXTRA_VIDEO_TYPE, VIDEO_TYPE_REDGIFS);
            intent.putExtra(EXTRA_REDGIFS_ID, post.getRedgifsId());
        } else if (post.isStreamable()) {
            intent.putExtra(EXTRA_VIDEO_TYPE, VIDEO_TYPE_STREAMABLE);
            intent.putExtra(EXTRA_STREAMABLE_SHORT_CODE, post.getStreamableShortCode());
        } else {
            intent.putExtra(EXTRA_VIDEO_TYPE, post.isImgur() ? VIDEO_TYPE_IMGUR : VIDEO_TYPE_DIRECT);
        }
        intent.putExtra(EXTRA_POST, post);
        intent.putExtra(EXTRA_IS_NSFW, post.isNSFW());
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ((Infinity) getApplication()).getAppComponent().inject(this);

        boolean systemDefault = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
        int systemThemeType = Integer.parseInt(mSharedPreferences.getString(SharedPreferencesUtils.THEME_KEY, "2"));
        switch (systemThemeType) {
            case 0:
                AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_NO);
                getTheme().applyStyle(R.style.Theme_Normal, true);
                break;
            case 1:
                AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_YES);
                if(mSharedPreferences.getBoolean(SharedPreferencesUtils.AMOLED_DARK_KEY, false)) {
                    getTheme().applyStyle(R.style.Theme_Normal_AmoledDark, true);
                } else {
                    getTheme().applyStyle(R.style.Theme_Normal_NormalDark, true);
                }
                break;
            case 2:
                if (systemDefault) {
                    AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_FOLLOW_SYSTEM);
                } else {
                    AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_AUTO_BATTERY);
                }
                if((getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO) {
                    getTheme().applyStyle(R.style.Theme_Normal, true);
                } else {
                    if(mSharedPreferences.getBoolean(SharedPreferencesUtils.AMOLED_DARK_KEY, false)) {
                        getTheme().applyStyle(R.style.Theme_Normal_AmoledDark, true);
                    } else {
                        getTheme().applyStyle(R.style.Theme_Normal_NormalDark, true);
                    }
                }
        }

        getTheme().applyStyle(FontStyle.valueOf(mSharedPreferences
                .getString(SharedPreferencesUtils.FONT_SIZE_KEY, FontStyle.Normal.name())).getResId(), true);

        getTheme().applyStyle(TitleFontStyle.valueOf(mSharedPreferences
                .getString(SharedPreferencesUtils.TITLE_FONT_SIZE_KEY, TitleFontStyle.Normal.name())).getResId(), true);

        getTheme().applyStyle(ContentFontStyle.valueOf(mSharedPreferences
                .getString(SharedPreferencesUtils.CONTENT_FONT_SIZE_KEY, ContentFontStyle.Normal.name())).getResId(), true);

        getTheme().applyStyle(FontFamily.valueOf(mSharedPreferences
                .getString(SharedPreferencesUtils.FONT_FAMILY_KEY, FontFamily.Default.name())).getResId(), true);

        getTheme().applyStyle(TitleFontFamily.valueOf(mSharedPreferences
                .getString(SharedPreferencesUtils.TITLE_FONT_FAMILY_KEY, TitleFontFamily.Default.name())).getResId(), true);

        getTheme().applyStyle(ContentFontFamily.valueOf(mSharedPreferences
                .getString(SharedPreferencesUtils.CONTENT_FONT_FAMILY_KEY, ContentFontFamily.Default.name())).getResId(), true);

        boolean zoomable = mSharedPreferences.getBoolean(SharedPreferencesUtils.PINCH_TO_ZOOM_VIDEO, false);
        if (zoomable) {
            setContentView(R.layout.activity_view_video_zoomable);
        } else {
            setContentView(R.layout.activity_view_video);
        }

        ButterKnife.bind(this);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        setTitle(" ");

        if (typeface != null) {
            titleTextView.setTypeface(typeface);
        }

        Resources resources = getResources();

        showSystemBars(true);

        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.USE_BOTTOM_TOOLBAR_IN_MEDIA_VIEWER, false)) {
            getSupportActionBar().hide();
            bottomAppBar.setVisibility(View.VISIBLE);
            backButton.setOnClickListener(view -> finish());
            downloadButton.setOnClickListener(view -> requestPermissionAndDownload());
            playbackSpeedButton.setOnClickListener(view -> changePlaybackSpeed());
        } else {
            ActionBar actionBar = getSupportActionBar();
            Drawable upArrow = resources.getDrawable(R.drawable.ic_arrow_back_white_24dp);
            actionBar.setHomeAsUpIndicator(upArrow);
            actionBar.setBackgroundDrawable(new ColorDrawable(resources.getColor(R.color.transparentActionBarAndExoPlayerControllerColor)));
        }

        if (!mSharedPreferences.getBoolean(SharedPreferencesUtils.VIDEO_PLAYER_IGNORE_NAV_BAR, false)) {
            NavigationBarMargins.apply(findViewById(R.id.linear_layout_exo_playback_control_view));
        }

        haulerView.setOnDragDismissedListener(dragDirection -> {
            int slide = dragDirection == DragDirection.UP ? R.anim.slide_out_up : R.anim.slide_out_down;
            finish();
            overridePendingTransition(0, slide);
        });

        Intent intent = getIntent();
        isNSFW = intent.getBooleanExtra(EXTRA_IS_NSFW, false);
        if (savedInstanceState == null) {
            resumePosition = intent.getLongExtra(EXTRA_PROGRESS_SECONDS, -1);
            if (mSharedPreferences.getBoolean(SharedPreferencesUtils.VIDEO_PLAYER_AUTOMATIC_LANDSCAPE_ORIENTATION, false)) {
                originalOrientation = resources.getConfiguration().orientation;
                try {
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);

                    if (android.provider.Settings.System.getInt(getContentResolver(),
                            Settings.System.ACCELEROMETER_ROTATION, 0) == 1) {
                        OrientationEventListener orientationEventListener = new OrientationEventListener(this) {
                            @Override
                            public void onOrientationChanged(int orientation) {
                                int epsilon = 10;
                                int leftLandscape = 90;
                                int rightLandscape = 270;
                                if(epsilonCheck(orientation, leftLandscape, epsilon) ||
                                        epsilonCheck(orientation, rightLandscape, epsilon)) {
                                    try {
                                        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
                                        disable();
                                    } catch (Exception ignore) {}
                                }
                            }

                            private boolean epsilonCheck(int a, int b, int epsilon) {
                                return a > b - epsilon && a < b + epsilon;
                            }
                        };
                        orientationEventListener.enable();
                    }
                } catch (Exception ignore) {
                }
            }
        }

        Post post = intent.getParcelableExtra(EXTRA_POST);
        if (post != null) {
            titleTextView.setText(post.getTitle());
            // Downloads can go into a folder for each community.
            subredditName = post.getSubredditName();
        }

        player = new ExoPlayer.Builder(this).build();

        if (zoomable) {
            PlayerControlView playerControlView = findViewById(R.id.player_control_view_view_video_activity);
            playerControlView.addVisibilityListener(visibility -> showSystemBars(visibility == View.VISIBLE));
            playerControlView.setPlayer(player);

            ZoomSurfaceView zoomSurfaceView = findViewById(R.id.zoom_surface_view_view_video_activity);
            player.addListener(new Player.Listener() {
                @Override
                public void onVideoSizeChanged(@NonNull VideoSize videoSize) {
                    try {
                        zoomSurfaceView.setContentSize(videoSize.width, videoSize.height);
                    } catch (java.nio.BufferOverflowException e) {
                        android.util.Log.w("ViewVideoActivity", "Unable to resize the video surface", e);
                    }
                }
            });
            zoomSurfaceView.addCallback(new ZoomSurfaceView.Callback() {
                @Override
                public void onZoomSurfaceCreated(@NonNull ZoomSurfaceView zoomSurfaceView) {
                    player.setVideoSurface(zoomSurfaceView.getSurface());
                }

                @Override
                public void onZoomSurfaceDestroyed(@NonNull ZoomSurfaceView zoomSurfaceView) {

                }
            });
            zoomSurfaceView.getEngine().addListener(new ZoomEngine.Listener() {
                @Override
                public void onUpdate(@NonNull ZoomEngine zoomEngine, @NonNull Matrix matrix) {
                    if (zoomEngine.getZoom() < 1.00001) {
                        haulerView.setDragEnabled(true);
                        nestedScrollView.setScrollEnabled(true);
                    } else {
                        haulerView.setDragEnabled(false);
                        nestedScrollView.setScrollEnabled(false);
                    }
                }

                @Override
                public void onIdle(@NonNull ZoomEngine zoomEngine) {

                }
            });
            zoomSurfaceView.setOnClickListener(view -> {
                if (playerControlView.isVisible()) {
                    playerControlView.hide();
                } else {
                    playerControlView.show();
                }
            });
        } else {
            PlayerView videoPlayerView = findViewById(R.id.player_view_view_video_activity);
            videoPlayerView.setPlayer(player);
            videoPlayerView.setControllerVisibilityListener(visibility -> showSystemBars(visibility == View.VISIBLE));
        }

        videoType = intent.getIntExtra(EXTRA_VIDEO_TYPE, VIDEO_TYPE_DIRECT);
        if (savedInstanceState == null) {
            mVideoUri = intent.getData();
            setPlaybackSpeed(Integer.parseInt(mSharedPreferences.getString(SharedPreferencesUtils.DEFAULT_PLAYBACK_SPEED, "100")));
        } else {
            mVideoUri = savedInstanceState.getParcelable(VIDEO_URI_STATE);
            resumePosition = savedInstanceState.getLong(POSITION_STATE);
            setPlaybackSpeed(savedInstanceState.getInt(PLAYBACK_SPEED_STATE));
        }
        preparePlayer(savedInstanceState);
        if (mVideoUri == null) {
            lookUp();
        } else {
            play();
        }
    }

    private void showSystemBars(boolean areShown) {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        if (!areShown) {
            flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    /** Only the page of the video is known. Asks its website for the file. */
    private void lookUp() {
        progressBar.setVisibility(View.VISIBLE);
        ApiCall.Listener<VideoLookup.Video> listener = new ApiCall.Listener<>() {
            @Override
            public void onSuccess(VideoLookup.Video video) {
                if (isDestroyed()) {
                    return;
                }
                progressBar.setVisibility(View.GONE);
                if (titleTextView.getText().length() == 0) {
                    titleTextView.setText(video.title);
                }
                mVideoUri = Uri.parse(video.address);
                play();
            }

            @Override
            public void onFailure(LoadFailure failure) {
                if (!isDestroyed()) {
                    progressBar.setVisibility(View.GONE);
                    offerRetry();
                }
            }
        };
        if (videoType == VIDEO_TYPE_REDGIFS) {
            // Some links name the size after the id.
            videos.findOnRedgifs(getIntent().getStringExtra(EXTRA_REDGIFS_ID).split("-", 2)[0], listener);
        } else {
            videos.findOnStreamable(getIntent().getStringExtra(EXTRA_STREAMABLE_SHORT_CODE), listener);
        }
    }

    private void play() {
        DataSource.Factory source = new CacheDataSource.Factory().setCache(mSimpleCache).setUpstreamDataSourceFactory(
                new DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(APIUtils.USER_AGENT));
        player.setMediaSource(new ProgressiveMediaSource.Factory(source).createMediaSource(MediaItem.fromUri(mVideoUri)));
        if (resumePosition > 0) {
            player.seekTo(resumePosition);
        }
        player.prepare();
    }

    private void offerRetry() {
        Snackbar.make(coordinatorLayout, R.string.error_loading_video, Snackbar.LENGTH_INDEFINITE).setAction(R.string.retry, view -> {
            if (videoType == VIDEO_TYPE_REDGIFS || videoType == VIDEO_TYPE_STREAMABLE) {
                // These websites change the addresses of their files.
                lookUp();
            } else {
                play();
            }
        }).show();
    }

    private void preparePlayer(Bundle savedInstanceState) {
        if (mSharedPreferences.getBoolean(SharedPreferencesUtils.LOOP_VIDEO, true)) {
            player.setRepeatMode(Player.REPEAT_MODE_ALL);
        } else {
            player.setRepeatMode(Player.REPEAT_MODE_OFF);
        }
        player.setPlayWhenReady(true);
        wasPlaying = true;

        isMute = savedInstanceState != null ? savedInstanceState.getBoolean(IS_MUTE_STATE)
                : mSharedPreferences.getBoolean(SharedPreferencesUtils.MUTE_VIDEO, false)
                || mSharedPreferences.getBoolean(SharedPreferencesUtils.MUTE_NSFW_VIDEO, false) && isNSFW;
        player.setVolume(isMute ? 0f : 1f);
        muteButton.setIconResource(isMute ? R.drawable.ic_mute_24dp : R.drawable.ic_unmute_24dp);

        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                getWindow().getDecorView().setKeepScreenOn(isPlaying);
            }

            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                resumePosition = player.getCurrentPosition();
                offerRetry();
            }

            @Override
            public void onTracksChanged(@NonNull Tracks tracks) {
                muteButton.setVisibility(tracks.containsType(C.TRACK_TYPE_AUDIO) ? View.VISIBLE : View.GONE);
            }
        });
        muteButton.setOnClickListener(view -> {
            isMute = !isMute;
            player.setVolume(isMute ? 0f : 1f);
            muteButton.setIconResource(isMute ? R.drawable.ic_mute_24dp : R.drawable.ic_unmute_24dp);
        });
    }

    private void changePlaybackSpeed() {
        PlaybackSpeedBottomSheetFragment playbackSpeedBottomSheetFragment = new PlaybackSpeedBottomSheetFragment();
        Bundle bundle = new Bundle();
        bundle.putInt(PlaybackSpeedBottomSheetFragment.EXTRA_PLAYBACK_SPEED, playbackSpeed);
        playbackSpeedBottomSheetFragment.setArguments(bundle);
        playbackSpeedBottomSheetFragment.show(getSupportFragmentManager(), playbackSpeedBottomSheetFragment.getTag());
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.view_video_activity, menu);
        for (int i = 0; i < menu.size(); i++) {
            Utils.setTitleWithCustomFontToMenuItem(typeface, menu.getItem(i), null);
        }
        return true;
    }

    @Override
    public void finish() {
        // Stop the sound as soon as the viewer starts closing rather than when it is destroyed.
        if (player != null) {
            player.stop();
        }
        super.finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        player.seekToDefaultPosition();
        player.stop(true);
        player.release();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == android.R.id.home) {
            finish();
            return true;
        } else if (itemId == R.id.action_download_view_video_activity) {
            requestPermissionAndDownload();
            return true;
        } else if (itemId == R.id.action_playback_speed_view_video_activity) {
            changePlaybackSpeed();
            return true;
        }

        return false;
    }

    public void setPlaybackSpeed(int speed100X) {
        this.playbackSpeed = speed100X <= 0 ? 100 : speed100X;
        player.setPlaybackParameters(new PlaybackParameters(this.playbackSpeed / 100.0f));
    }

    private void requestPermissionAndDownload() {
        if (isDownloading) {
            return;
        }
        if (mVideoUri == null) {
            Toast.makeText(this, R.string.fetching_video_info_please_wait, Toast.LENGTH_SHORT).show();
            return;
        }
        isDownloading = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {

                // Permission is not granted
                // No explanation needed; request the permission
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE);
            } else {
                // Permission has already been granted
                download();
            }
        } else {
            download();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (wasPlaying) {
            player.setPlayWhenReady(true);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        wasPlaying = player.getPlayWhenReady();
        player.setPlayWhenReady(false);
        if (originalOrientation != null) {
            try {
                setRequestedOrientation(originalOrientation);
            } catch (Exception ignore) {}
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_WRITE_EXTERNAL_STORAGE && grantResults.length > 0) {
            if (grantResults[0] == PackageManager.PERMISSION_DENIED) {
                Toast.makeText(this, R.string.no_storage_permission, Toast.LENGTH_SHORT).show();
            } else if (grantResults[0] == PackageManager.PERMISSION_GRANTED && isDownloading) {
                download();
            }
            isDownloading = false;
        }
    }

    private String getFileName() {
        switch (videoType) {
            case VIDEO_TYPE_REDGIFS:
                return "Redgifs-" + getIntent().getStringExtra(EXTRA_REDGIFS_ID) + ".mp4";
            case VIDEO_TYPE_STREAMABLE:
                return "Streamable-" + getIntent().getStringExtra(EXTRA_STREAMABLE_SHORT_CODE) + ".mp4";
            default:
                return (videoType == VIDEO_TYPE_IMGUR ? "imgur-" : "") + DownloadFileName.fromUrl(mVideoUri.toString(), "video.mp4");
        }
    }

    private void download() {
        isDownloading = false;

        Intent intent = new Intent(this, DownloadMediaService.class)
                .putExtra(DownloadMediaService.EXTRA_URL, mVideoUri.toString())
                .putExtra(DownloadMediaService.EXTRA_MEDIA_TYPE, DownloadMediaService.EXTRA_MEDIA_TYPE_VIDEO)
                .putExtra(DownloadMediaService.EXTRA_FILE_NAME, getFileName())
                .putExtra(DownloadMediaService.EXTRA_SUBREDDIT_NAME, subredditName)
                .putExtra(DownloadMediaService.EXTRA_IS_NSFW, isNSFW);
        ContextCompat.startForegroundService(this, intent);
        Toast.makeText(this, R.string.download_started, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(IS_MUTE_STATE, isMute);
        outState.putParcelable(VIDEO_URI_STATE, mVideoUri);
        outState.putLong(POSITION_STATE, mVideoUri == null ? resumePosition : player.getCurrentPosition());
        outState.putInt(PLAYBACK_SPEED_STATE, playbackSpeed);
    }

    @Override
    public void setCustomFont(Typeface typeface, Typeface titleTypeface, Typeface contentTypeface) {
        this.typeface = typeface;
    }
}
