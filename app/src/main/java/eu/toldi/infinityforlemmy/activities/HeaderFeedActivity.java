package eu.toldi.infinityforlemmy.activities;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.graphics.Insets;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;

import eu.toldi.infinityforlemmy.AppBarStateChangeListener;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.apis.ApiCall;
import eu.toldi.infinityforlemmy.apis.LoadFailure;
import eu.toldi.infinityforlemmy.blocks.Block;
import eu.toldi.infinityforlemmy.blocks.Blocks;
import eu.toldi.infinityforlemmy.media.Media;
import eu.toldi.infinityforlemmy.utils.LemmyUtils;
import eu.toldi.infinityforlemmy.utils.MediaKind;
import eu.toldi.infinityforlemmy.utils.Utils;

/** A screen about a community or a person, with their pictures, names and numbers above the pages. */
abstract class HeaderFeedActivity extends FeedActivity {
    /** Of the community or the person, for example android@lemmy.world. */
    String fullName;

    private View root;
    private View header;
    private int topInset;

    @Override
    protected boolean hasHeader() {
        return true;
    }

    @Override
    protected void showScreen(@NonNull View root) {
        this.root = root;
        header = root.findViewById(R.id.header);
        super.showScreen(root);

        AppBarLayout appBar = findViewById(R.id.appbar_layout);
        CollapsingToolbarLayout collapsingToolbar = findViewById(R.id.collapsing_toolbar_layout);
        View toolbar = findViewById(R.id.toolbar);
        TabLayout tabs = findViewById(R.id.tab_layout);
        appBar.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                collapsingToolbar.setScrimVisibleHeightTrigger(toolbar.getHeight() + tabs.getHeight() + 2 * topInset));
        appBar.addOnOffsetChangedListener(new AppBarStateChangeListener() {
            @Override
            public void onStateChanged(AppBarLayout appBarLayout, State state) {
                if (state == State.EXPANDED) {
                    showColors(tabs, mCustomThemeWrapper.getTabLayoutWithExpandedCollapsingToolbarTextColor(),
                            mCustomThemeWrapper.getTabLayoutWithExpandedCollapsingToolbarTabIndicator(),
                            mCustomThemeWrapper.getTabLayoutWithExpandedCollapsingToolbarTabBackground());
                } else if (state == State.COLLAPSED) {
                    showColors(tabs, mCustomThemeWrapper.getTabLayoutWithCollapsedCollapsingToolbarTextColor(),
                            mCustomThemeWrapper.getTabLayoutWithCollapsedCollapsingToolbarTabIndicator(),
                            mCustomThemeWrapper.getTabLayoutWithCollapsedCollapsingToolbarTabBackground());
                }
            }
        });
    }

    private static void showColors(TabLayout tabs, @ColorInt int text, @ColorInt int indicator, @ColorInt int background) {
        tabs.setTabTextColors(text, text);
        tabs.setSelectedTabIndicatorColor(indicator);
        tabs.setBackgroundColor(background);
    }

    @NonNull
    @Override
    protected Insets applyInsets(@NonNull Insets insets) {
        Insets free = super.applyInsets(insets);
        topInset = free.top;
        int padding = (int) Utils.convertDpToPixel(16, this);
        header.setPadding(padding + free.left, header.getPaddingTop(), padding + free.right, header.getPaddingBottom());
        // It stays in the middle above the name, and the picture behind it as wide as the screen.
        findViewById(R.id.icon_gif_image_view).setTranslationX((free.left - free.right) / 2f);
        return free;
    }

    @Override
    protected void applyCustomTheme() {
        super.applyCustomTheme();
        header.setBackgroundColor(mCustomThemeWrapper.getTabLayoutWithExpandedCollapsingToolbarTabBackground());
        TextView fullNameView = header.findViewById(R.id.full_name_text_view);
        fullNameView.setTextColor(mCustomThemeWrapper.getSecondaryTextColor());
        if (typeface != null) {
            header.<TextView>findViewById(R.id.title_text_view).setTypeface(typeface);
            fullNameView.setTypeface(typeface);
        }
        applyStatisticsTheme((ViewGroup) header.findViewById(R.id.statistics));
    }

    /** @param name of a community or person; without a host it is one of the current instance */
    String addOwnHost(String name) {
        return LemmyUtils.fullName(name, mAccountName == null ? mRetrofit.getBaseURL() : LemmyUtils.splitFullName(mAccountName)[1]);
    }

    void showNames(String name, CharSequence fullName) {
        setTitle(name);
        header.<TextView>findViewById(R.id.title_text_view).setText(name);
        header.<TextView>findViewById(R.id.full_name_text_view).setText(fullName);
    }

    /** Opens the whole image when the view is tapped. */
    void openWhenTapped(View view, String url, String fileNameEnd, @StringRes int description) {
        String name = LemmyUtils.splitFullName(fullName)[0];
        Media media = new Media(url, MediaKind.IMAGE, name + fileNameEnd, "");
        view.setOnClickListener(url.isEmpty() ? null : tapped -> startActivity(MediaActivity.intent(this, media, fullName)));
        view.setClickable(!url.isEmpty());
        view.setContentDescription(url.isEmpty() ? null : getString(description));
    }

    /** @param path to this community or person on the instance, such as /c/android@lemmy.world */
    void share(String path) {
        shareText(mRetrofit.getBaseURL() + path);
    }

    /** @return whether the user is signed in; if not, they are told that they have to be */
    boolean requireAccount() {
        if (mAccessToken == null) {
            Toast.makeText(this, R.string.login_first, Toast.LENGTH_SHORT).show();
        }
        return mAccessToken != null;
    }

    void askToBlock(@StringRes int title, Block block) {
        new MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialogTheme)
                .setTitle(title)
                .setMessage(R.string.are_you_sure)
                .setPositiveButton(R.string.yes, (dialog, which) -> setBlocked(block, true))
                .setNegativeButton(R.string.no, null)
                .show();
    }

    void setBlocked(Block block, boolean blocked) {
        Blocks.change(mRedditDataRoomDatabase, mRetrofit.getRetrofit(), mAccessToken, block, blocked, new ApiCall.Listener<>() {
            @Override
            public void onSuccess(Boolean isBlocked) {
                onBlockChanged(isBlocked);
                showMessage(Blocks.describe(HeaderFeedActivity.this, block.kind, isBlocked, null), null);
                refresh();
            }

            @Override
            public void onFailure(LoadFailure failure) {
                showMessage(Blocks.describe(HeaderFeedActivity.this, block.kind, blocked, failure), null);
            }
        });
    }

    protected void onBlockChanged(boolean isBlocked) {
    }

    void showMessage(String message, @Nullable View.OnClickListener retry) {
        Snackbar snackbar = Snackbar.make(root, message, Snackbar.LENGTH_LONG);
        if (retry != null) {
            snackbar.setAction(R.string.retry, retry);
        }
        snackbar.show();
    }
}
