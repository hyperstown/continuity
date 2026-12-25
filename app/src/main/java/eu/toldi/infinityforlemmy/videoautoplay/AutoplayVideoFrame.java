package eu.toldi.infinityforlemmy.videoautoplay;

import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.video.VideoSize;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.post.Post;

/**
 * The box of a video that plays in a list: its shape, its thumbnail, what a tap does and whether the sound is on.
 *
 * <p>Lemmy does not say how large a video is. The box starts with the shape of the thumbnail, or 16:9 without one, and
 * takes the video's own shape once the player knows it. Shapes are remembered, so a video keeps its box when it scrolls
 * back into view or its post is opened.
 */
public final class AutoplayVideoFrame {
    private static final float DEFAULT_RATIO = 16 / 9f;
    // A tall video leaves room in the window, so that it can be seen whole and scrolled past.
    private static final float MAX_SHARE_OF_WINDOW_HEIGHT = 0.8f;
    // Width divided by height, by the address of the post's link.
    private static final LruCache<String, Float> KNOWN_RATIOS = new LruCache<>(200);

    private final AspectRatioFrameLayout frame;
    private final ImageView thumbnail;
    private final PlayerView player;
    private final ImageView muteButton;
    // Shown next to the hidden controls when a tap opens the video in full screen, or null.
    @Nullable
    private final ImageView cornerMuteButton;
    private String address = "";
    private boolean fixedShape;
    private boolean hasSound;

    /**
     * @param muteButton         the button in the player's controls, whose click listener turns the sound on and off
     * @param fullscreenButton   the button whose click listener opens the video in full screen
     * @param tapOpensFullScreen whether a tap on the playing video opens it in full screen instead of showing the
     *                           player's controls, which touching and holding does then
     */
    public AutoplayVideoFrame(@NonNull AspectRatioFrameLayout frame, @NonNull ImageView thumbnail,
                              @NonNull PlayerView player, @NonNull ImageView muteButton, @NonNull View fullscreenButton,
                              boolean tapOpensFullScreen) {
        this.frame = frame;
        this.thumbnail = thumbnail;
        this.player = player;
        this.muteButton = muteButton;
        thumbnail.setScaleType(ImageView.ScaleType.FIT_CENTER);
        thumbnail.setOnClickListener(view -> fullscreenButton.performClick());
        if (!tapOpensFullScreen) {
            // PlayerView shows and hides its controls by itself.
            cornerMuteButton = null;
            return;
        }
        player.setOnClickListener(view -> {
            // PlayerView toggles its controls before it reports the tap.
            player.hideController();
            fullscreenButton.performClick();
        });
        player.setOnLongClickListener(view -> {
            player.showController();
            return true;
        });
        float density = frame.getResources().getDisplayMetrics().density;
        cornerMuteButton = new ImageView(frame.getContext());
        cornerMuteButton.setId(R.id.corner_mute_button_autoplay_video);
        cornerMuteButton.setBackgroundResource(R.drawable.exo_player_control_button_circular_background);
        int padding = (int) (8 * density);
        cornerMuteButton.setPadding(padding, padding, padding, padding);
        cornerMuteButton.setVisibility(View.GONE);
        cornerMuteButton.setOnClickListener(view -> muteButton.performClick());
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        int margin = (int) (8 * density);
        params.setMargins(margin, margin, margin, margin);
        frame.addView(cornerMuteButton, params);
        player.setControllerVisibilityListener(visibility -> updateCornerMuteButton());
    }

    /**
     * @param preview    the post's thumbnail, if it has one
     * @param fixedShape whether the user wants every preview to have the same height
     */
    public void bind(@NonNull Post post, @Nullable Post.Preview preview, boolean fixedShape, @NonNull RequestManager glide,
                     @NonNull DownsampleStrategy downsampleStrategy) {
        address = post.getUrl() == null ? "" : post.getUrl();
        this.fixedShape = fixedShape;
        Float known = KNOWN_RATIOS.get(address);
        if (known == null && preview != null && preview.getPreviewWidth() > 0 && preview.getPreviewHeight() > 0) {
            known = (float) preview.getPreviewWidth() / preview.getPreviewHeight();
        }
        boolean guessed = known == null;
        fit(guessed ? DEFAULT_RATIO : known);

        thumbnail.setVisibility(View.VISIBLE);
        if (preview == null) {
            glide.clear(thumbnail);
            return;
        }
        glide.load(preview.getPreviewUrl()).centerInside().downsample(downsampleStrategy)
                .addListener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
                        // The player may have reported the video's own shape in the meantime.
                        if (guessed && KNOWN_RATIOS.get(address) == null && resource.getIntrinsicHeight() > 0) {
                            fit((float) resource.getIntrinsicWidth() / resource.getIntrinsicHeight());
                        }
                        return false;
                    }
                }).into(thumbnail);
    }

    /** Takes the shape of the video that plays. */
    public void onVideoSizeChanged(@NonNull VideoSize size) {
        // The player reports an empty size when it lets go of the video.
        if (size.width > 0 && size.height > 0) {
            float ratio = size.width * size.pixelWidthHeightRatio / size.height;
            if (!address.isEmpty()) {
                KNOWN_RATIOS.put(address, ratio);
            }
            fit(ratio);
        }
    }

    /** Uncovers the video once it has something to show. */
    public void onRenderedFirstFrame(@NonNull RequestManager glide) {
        glide.clear(thumbnail);
        thumbnail.setVisibility(View.GONE);
    }

    /** Shows whether the sound is off, or no sound button at all for a video without sound (null). */
    public void showSound(@Nullable Boolean muted) {
        hasSound = muted != null;
        muteButton.setVisibility(hasSound ? View.VISIBLE : View.GONE);
        if (hasSound) {
            showSound(muteButton, muted);
            if (cornerMuteButton != null) {
                showSound(cornerMuteButton, muted);
            }
        }
        updateCornerMuteButton();
    }

    private static void showSound(ImageView button, boolean muted) {
        button.setImageResource(muted ? R.drawable.ic_mute_24dp : R.drawable.ic_unmute_24dp);
        button.setContentDescription(button.getContext().getString(muted ? R.string.unmute : R.string.mute));
    }

    public void recycle(@NonNull RequestManager glide) {
        glide.clear(thumbnail);
        thumbnail.setVisibility(View.GONE);
        showSound(null);
        address = "";
    }

    private void updateCornerMuteButton() {
        if (cornerMuteButton != null) {
            cornerMuteButton.setVisibility(hasSound && !player.isControllerVisible() ? View.VISIBLE : View.GONE);
        }
    }

    private void fit(float ratio) {
        if (fixedShape) {
            frame.setAspectRatio(1);
            return;
        }
        DisplayMetrics window = frame.getResources().getDisplayMetrics();
        float width = frame.getWidth() > 0 ? frame.getWidth() : window.widthPixels;
        frame.setAspectRatio(Math.max(ratio, width / (MAX_SHARE_OF_WINDOW_HEIGHT * window.heightPixels)));
    }
}
