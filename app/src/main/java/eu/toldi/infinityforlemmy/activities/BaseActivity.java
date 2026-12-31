package eu.toldi.infinityforlemmy.activities;

import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY;
import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO;
import static androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.util.Consumer;
import androidx.core.view.MenuItemCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.shape.RelativeCornerSize;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.tabs.TabLayout;

import java.lang.reflect.Field;
import java.util.Locale;

import eu.toldi.infinityforlemmy.ActivityToolbarInterface;
import eu.toldi.infinityforlemmy.AppBarStateChangeListener;
import eu.toldi.infinityforlemmy.Infinity;
import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;
import eu.toldi.infinityforlemmy.customviews.slidr.Slidr;
import eu.toldi.infinityforlemmy.customviews.slidr.widget.SliderPanel;
import eu.toldi.infinityforlemmy.font.ContentFontFamily;
import eu.toldi.infinityforlemmy.font.ContentFontStyle;
import eu.toldi.infinityforlemmy.font.FontFamily;
import eu.toldi.infinityforlemmy.font.FontStyle;
import eu.toldi.infinityforlemmy.font.OwnFonts;
import eu.toldi.infinityforlemmy.font.TitleFontFamily;
import eu.toldi.infinityforlemmy.font.TitleFontStyle;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;
import eu.toldi.infinityforlemmy.utils.Utils;

public abstract class BaseActivity extends AppCompatActivity {
    public static final int IGNORE_MARGIN = -1;

    private boolean immersiveInterface;
    private boolean changeStatusBarIconColor;
    private boolean transparentStatusBarAfterToolbarCollapsed;
    private boolean hasDrawerLayout = false;
    private boolean isImmersiveInterfaceApplicable = true;
    private int systemVisibilityToolbarExpanded = 0;
    private int systemVisibilityToolbarCollapsed = 0;
    public CustomThemeWrapper customThemeWrapper;
    public Typeface typeface;
    public Typeface titleTypeface;
    public Typeface contentTypeface;
    /** Follows a swipe to the right, which closes the screen; null if the user turned that off. */
    @Nullable
    private SliderPanel sliderPanel;
    /** The pages of this screen, if it has any. */
    @Nullable
    ViewPager2 pages;
    private boolean isOnFirstPage = true;
    private boolean isHeldStill;
    private final Handler translucencyHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        customThemeWrapper = getCustomThemeWrapper();
        OwnFonts fonts = ((Infinity) getApplication()).getAppComponent().fonts();
        typeface = fonts.get(OwnFonts.Use.APP);
        titleTypeface = fonts.get(OwnFonts.Use.TITLES);
        contentTypeface = fonts.get(OwnFonts.Use.CONTENT);

        SharedPreferences mSharedPreferences = getDefaultSharedPreferences();

        String language = mSharedPreferences.getString(SharedPreferencesUtils.LANGUAGE, SharedPreferencesUtils.LANGUAGE_DEFAULT_VALUE);
        Locale systemLocale = Resources.getSystem().getConfiguration().locale;
        Locale locale;
        if (language.equals(SharedPreferencesUtils.LANGUAGE_DEFAULT_VALUE)) {
            language = systemLocale.getLanguage();
            locale = new Locale(language, systemLocale.getCountry());
        } else {
            if (language.contains("-")) {
                locale = new Locale(language.substring(0, 2), language.substring(4));
            } else {
                locale = new Locale(language);
            }
        }
        Locale.setDefault(locale);
        Resources resources = getResources();
        Configuration config = resources.getConfiguration();
        config.setLocale(locale);
        resources.updateConfiguration(config, resources.getDisplayMetrics());

        boolean systemDefault = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
        int systemThemeType = Integer.parseInt(mSharedPreferences.getString(SharedPreferencesUtils.THEME_KEY, "2"));
        immersiveInterface = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                mSharedPreferences.getBoolean(SharedPreferencesUtils.IMMERSIVE_INTERFACE_KEY, true);
        if (immersiveInterface && config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            immersiveInterface = !mSharedPreferences.getBoolean(SharedPreferencesUtils.DISABLE_IMMERSIVE_INTERFACE_IN_LANDSCAPE_MODE, false);
        }
        switch (systemThemeType) {
            case 0:
                AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_NO);
                getTheme().applyStyle(R.style.Theme_Normal, true);
                customThemeWrapper.setThemeType(CustomThemeWrapper.LIGHT);
                break;
            case 1:
                AppCompatDelegate.setDefaultNightMode(MODE_NIGHT_YES);
                if(mSharedPreferences.getBoolean(SharedPreferencesUtils.AMOLED_DARK_KEY, false)) {
                    getTheme().applyStyle(R.style.Theme_Normal_AmoledDark, true);
                    customThemeWrapper.setThemeType(CustomThemeWrapper.AMOLED);
                } else {
                    getTheme().applyStyle(R.style.Theme_Normal_NormalDark, true);
                    customThemeWrapper.setThemeType(CustomThemeWrapper.DARK);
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
                    customThemeWrapper.setThemeType(CustomThemeWrapper.LIGHT);
                } else {
                    if(mSharedPreferences.getBoolean(SharedPreferencesUtils.AMOLED_DARK_KEY, false)) {
                        getTheme().applyStyle(R.style.Theme_Normal_AmoledDark, true);
                        customThemeWrapper.setThemeType(CustomThemeWrapper.AMOLED);
                    } else {
                        getTheme().applyStyle(R.style.Theme_Normal_NormalDark, true);
                        customThemeWrapper.setThemeType(CustomThemeWrapper.DARK);
                    }
                }
        }

        boolean userDefinedChangeStatusBarIconColorInImmersiveInterface =
                customThemeWrapper.isChangeStatusBarIconColorAfterToolbarCollapsedInImmersiveInterface();
        if (immersiveInterface && isImmersiveInterfaceApplicable) {
            changeStatusBarIconColor = userDefinedChangeStatusBarIconColorInImmersiveInterface;
        } else {
            changeStatusBarIconColor = false;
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

        Window window = getWindow();
        View decorView = window.getDecorView();
        boolean isLightStatusbar = customThemeWrapper.isLightStatusBar();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            boolean isLightNavBar = customThemeWrapper.isLightNavBar();
            if (isLightStatusbar) {
                if (isLightNavBar) {
                    systemVisibilityToolbarExpanded = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    if (changeStatusBarIconColor) {
                        systemVisibilityToolbarCollapsed = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    } else {
                        systemVisibilityToolbarCollapsed = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                } else {
                    systemVisibilityToolbarExpanded = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (!changeStatusBarIconColor) {
                        systemVisibilityToolbarCollapsed = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    }
                }
            } else {
                if (isLightNavBar) {
                    systemVisibilityToolbarExpanded = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    if (changeStatusBarIconColor) {
                        systemVisibilityToolbarCollapsed = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                } else {
                    if (changeStatusBarIconColor) {
                        systemVisibilityToolbarCollapsed = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    }
                }
            }
            decorView.setSystemUiVisibility(systemVisibilityToolbarExpanded);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                // Android 15 always draws apps edge to edge. Without the immersive interface, keep content below the
                // status bar and beside the cutout on a bar-colored background, as older versions do.
                ViewCompat.setOnApplyWindowInsetsListener(window.getDecorView(), new OnApplyWindowInsetsListener() {
                    @Override
                    public @NonNull WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                        if (!isImmersiveInterface()) {
                            Insets inset = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                            v.setBackgroundColor(customThemeWrapper.getColorPrimary());
                            v.setPadding(inset.left, inset.top, inset.right, 0);
                        }
                        return insets;
                    }
                });
            }
            if (!isImmersiveInterface()) {
                window.setNavigationBarColor(customThemeWrapper.getNavBarColor());
                if (!hasDrawerLayout) {
                    window.setStatusBarColor(customThemeWrapper.getColorPrimaryDark());
                }
            } else {
                window.setNavigationBarColor(Color.TRANSPARENT);
                window.setStatusBarColor(Color.TRANSPARENT);
            }
        } else {
            if (isLightStatusbar) {
                decorView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
                systemVisibilityToolbarExpanded = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (!changeStatusBarIconColor) {
                    systemVisibilityToolbarCollapsed = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                }
            } else if (changeStatusBarIconColor) {
                systemVisibilityToolbarCollapsed = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        // The user may come back from the settings.
        updateSwiping();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sliderPanel != null) {
            // A screen that comes back within the delay below must not turn opaque afterwards.
            translucencyHandler.removeCallbacksAndMessages(null);
            // Android also resumes a covered screen for a moment when it recreates it, and pauses it right after, which
            // cancels this. Otherwise what is behind it would show and could decide the orientation: over a home screen
            // that only knows portrait, a turned phone would rotate and recreate its screens without end.
            translucencyHandler.post(() -> setTranslucent(true));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Swipe-to-go-back needs a translucent window, which keeps the screens below it drawing. Once another screen
        // covers this one, stop being translucent so they can rest; onResume turns it back on.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sliderPanel != null && !isFinishing()) {
            translucencyHandler.removeCallbacksAndMessages(null);
            translucencyHandler.postDelayed(() -> setTranslucent(false), 500);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        translucencyHandler.removeCallbacksAndMessages(null);
    }

    protected abstract SharedPreferences getDefaultSharedPreferences();

    protected abstract CustomThemeWrapper getCustomThemeWrapper();

    protected abstract void applyCustomTheme();

    protected boolean isChangeStatusBarIconColor() {
        return changeStatusBarIconColor;
    }

    protected int getSystemVisibilityToolbarExpanded() {
        return systemVisibilityToolbarExpanded;
    }

    protected int getSystemVisibilityToolbarCollapsed() {
        return systemVisibilityToolbarCollapsed;
    }

    public boolean isImmersiveInterface() {
        return immersiveInterface && isImmersiveInterfaceApplicable;
    }

    /** Whether the screen must apply window insets itself: always on Android 15, which draws edge to edge. */
    public boolean isImmersiveInterfaceRespectForcedEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return true;
        }
        return immersiveInterface && isImmersiveInterfaceApplicable;
    }

    /**
     * Edge to edge only because Android 15 forces it. The window then pads the top and sides itself, so screens apply
     * only the bottom inset.
     */
    public boolean isForcedImmersiveInterface() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && !immersiveInterface;
    }

    protected void setToolbarGoToTop(Toolbar toolbar) {
        toolbar.setOnLongClickListener(view -> {
            if (BaseActivity.this instanceof ActivityToolbarInterface) {
                ((ActivityToolbarInterface) BaseActivity.this).onLongPress();
            }
            return true;
        });
    }

    protected void addOnOffsetChangedListener(AppBarLayout appBarLayout) {
        View decorView = getWindow().getDecorView();
        appBarLayout.addOnOffsetChangedListener(new AppBarStateChangeListener() {
            @Override
            public void onStateChanged(AppBarLayout appBarLayout, AppBarStateChangeListener.State state) {
                if (state == State.COLLAPSED) {
                    decorView.setSystemUiVisibility(getSystemVisibilityToolbarCollapsed());
                } else if (state == State.EXPANDED) {
                    decorView.setSystemUiVisibility(getSystemVisibilityToolbarExpanded());
                }
            }
        });
    }

    protected void setTransparentStatusBarAfterToolbarCollapsed() {
        this.transparentStatusBarAfterToolbarCollapsed = true;
    }

    protected void setHasDrawerLayout() {
        hasDrawerLayout = true;
    }

    public void setImmersiveModeNotApplicableBelowAndroid16() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }
        isImmersiveInterfaceApplicable = false;
    }

    /**
     * Window insets for a screen that Infinity has no counterpart for. The toolbar moves below the status bar inside
     * its colored app bar; the root keeps clear of the cutout, the navigation bar and, with includeIME, the keyboard.
     * Without a toolbar the root also keeps clear of the status bar. Below Android 15 these screens are not drawn
     * edge to edge, so nothing changes there.
     */
    public void applyEdgeToEdgeInsets(@NonNull View root, @Nullable View toolbar, boolean includeIME) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }
        if (toolbar == null && !isForcedImmersiveInterface()) {
            // The status bar's icons lie on the screen's own background then.
            WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightStatusBars(
                    MaterialColors.isColorLight(customThemeWrapper.getBackgroundColor()));
        }
        int left = root.getPaddingLeft();
        int top = root.getPaddingTop();
        int right = root.getPaddingRight();
        int bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets allInsets = Utils.getInsets(insets, includeIME, isForcedImmersiveInterface());
            root.setPadding(left + allInsets.left, top + (toolbar == null ? allInsets.top : 0),
                    right + allInsets.right, bottom + allInsets.bottom);
            if (toolbar != null) {
                setMargins(toolbar, IGNORE_MARGIN, allInsets.top, IGNORE_MARGIN, IGNORE_MARGIN);
            }
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /**
     * Lets the screen draw behind the system's bars, if it should.
     *
     * @param withKeyboard whether to keep clear of the keyboard, too
     * @param listener     keeps the views of the screen clear of the bars and the cutout
     */
    protected void drawBehindSystemBars(@NonNull View root, boolean withKeyboard, @NonNull Consumer<Insets> listener) {
        if (!isImmersiveInterfaceRespectForcedEdgeToEdge()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        }
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            listener.accept(Utils.getInsets(insets, withKeyboard, isForcedImmersiveInterface()));
            return insets;
        });
    }

    /** Sets the margins that are not {@link #IGNORE_MARGIN}. */
    public static <T extends View> void setMargins(T view, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams marginParams = (ViewGroup.MarginLayoutParams) lp;

            if (top >= 0) {
                marginParams.topMargin = top;
            }
            if (bottom >= 0) {
                marginParams.bottomMargin = bottom;
            }
            if (left >= 0) {
                marginParams.setMarginStart(left);
            }
            if (right >= 0) {
                marginParams.setMarginEnd(right);
            }

            view.setLayoutParams(marginParams);
        }
    }

    protected void applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(AppBarLayout appBarLayout, @Nullable CollapsingToolbarLayout collapsingToolbarLayout, Toolbar toolbar) {
        applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(appBarLayout, collapsingToolbarLayout, toolbar, true);
    }

    protected Snackbar applySnackBarTheme(Snackbar snackbar) {
        snackbar.setBackgroundTint(customThemeWrapper.getBackgroundColor());
        snackbar.setTextColor(customThemeWrapper.getSecondaryTextColor());
        snackbar.setActionTextColor(customThemeWrapper.getColorAccent());
        return snackbar;
    }

    /** A message that stays above a bar at the bottom of the screen, also when the keyboard opens. */
    protected Snackbar createMessageAbove(@NonNull View bar, @NonNull CharSequence text) {
        // Its distance is measured from the bottom of what it is put into. That must not be the root of the screen, whose padding
        // makes room for the keyboard and would count twice.
        Snackbar message = Snackbar.make(findViewById(android.R.id.content), text, Snackbar.LENGTH_LONG).setAnchorView(bar);
        message.setAnchorViewLayoutListenerEnabled(true);
        return applySnackBarTheme(message);
    }

    protected void applyAppBarLayoutAndCollapsingToolbarLayoutAndToolbarTheme(AppBarLayout appBarLayout, @Nullable CollapsingToolbarLayout collapsingToolbarLayout, Toolbar toolbar, boolean setToolbarBackgroundColor) {
        appBarLayout.setBackgroundColor(customThemeWrapper.getColorPrimary());
        if (collapsingToolbarLayout != null) {
            collapsingToolbarLayout.setContentScrimColor(customThemeWrapper.getColorPrimary());
        }
        if (setToolbarBackgroundColor) {
            toolbar.setBackgroundColor(customThemeWrapper.getColorPrimary());
        } else if (!isImmersiveInterface()) {
            int[] colors = {customThemeWrapper.getColorPrimary(), Color.TRANSPARENT};
            GradientDrawable gradientDrawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors);
            toolbar.setBackground(gradientDrawable);
        }
        toolbar.setTitleTextColor(customThemeWrapper.getToolbarPrimaryTextAndIconColor());
        toolbar.setSubtitleTextColor(customThemeWrapper.getToolbarSecondaryTextColor());
        if (toolbar.getNavigationIcon() != null) {
            toolbar.getNavigationIcon().setColorFilter(customThemeWrapper.getToolbarPrimaryTextAndIconColor(), android.graphics.PorterDuff.Mode.SRC_IN);
        }
        if (toolbar.getOverflowIcon() != null) {
            toolbar.getOverflowIcon().setColorFilter(customThemeWrapper.getToolbarPrimaryTextAndIconColor(), android.graphics.PorterDuff.Mode.SRC_IN);
        }
        if (typeface != null) {
            toolbar.addOnLayoutChangeListener((view, i, i1, i2, i3, i4, i5, i6, i7) -> {
                for (int j = 0; j < toolbar.getChildCount(); j++) {
                    if (toolbar.getChildAt(j) instanceof TextView) {
                        ((TextView) toolbar.getChildAt(j)).setTypeface(typeface);
                    }
                }
            });
        }
    }

    @SuppressLint("RestrictedApi")
    public boolean applyMenuItemTheme(Menu menu) {
        if (customThemeWrapper != null) {
            for (int i = 0; i < menu.size(); i++) {
                MenuItem item = menu.getItem(i);
                MenuItemImpl button = (MenuItemImpl) item;
                if (button.requestsActionButton() || button.requiresActionButton()) {
                    MenuItemCompat.setIconTintList(item, ColorStateList
                            .valueOf(customThemeWrapper.getToolbarPrimaryTextAndIconColor()));
                }
                Utils.setTitleWithCustomFontToMenuItem(typeface, item, null);
            }
        }
        return true;
    }

    protected void applyTabLayoutTheme(TabLayout tabLayout) {
        int toolbarAndTabBackgroundColor = customThemeWrapper.getColorPrimary();
        tabLayout.setBackgroundColor(toolbarAndTabBackgroundColor);
        tabLayout.setSelectedTabIndicatorColor(customThemeWrapper.getTabLayoutWithCollapsedCollapsingToolbarTabIndicator());
        tabLayout.setTabTextColors(customThemeWrapper.getTabLayoutWithCollapsedCollapsingToolbarTextColor(),
                customThemeWrapper.getTabLayoutWithCollapsedCollapsingToolbarTextColor());
    }

    /** Gives the texts and the fields of a form, such as one in a dialog, the colors and the font of the app. */
    public void applyFormTheme(@NonNull View form) {
        if (form instanceof ViewGroup) {
            ViewGroup parts = (ViewGroup) form;
            for (int i = 0; i < parts.getChildCount(); i++) {
                applyFormTheme(parts.getChildAt(i));
            }
        } else if (form instanceof TextView && (!(form instanceof Button) || form instanceof CompoundButton)) {
            TextView text = (TextView) form;
            Typeface current = text.getTypeface();
            text.setTextColor(customThemeWrapper.getPrimaryTextColor());
            text.setHintTextColor(customThemeWrapper.getSecondaryTextColor());
            // Without a font of the app this is the usual one, too. Fields for passwords would have another.
            text.setTypeface(typeface, current == null ? Typeface.NORMAL : current.getStyle());
        }
    }

    protected void applyButtonTheme(Button button){
        button.setBackgroundTintList(ColorStateList.valueOf(customThemeWrapper.getColorAccent()));
        button.setTextColor(customThemeWrapper.getFabIconColor());
    }

    protected void applyFABTheme(FloatingActionButton fab, boolean isCircular) {
        fab.setBackgroundTintList(ColorStateList.valueOf(customThemeWrapper.getColorAccent()));
        fab.setImageTintList(ColorStateList.valueOf(customThemeWrapper.getFabIconColor()));
        if (isCircular) {
            fab.setShapeAppearanceModel(fab.getShapeAppearanceModel().withCornerSize(new RelativeCornerSize(0.5f)));
        }
    }

    protected void fixViewPager2Sensitivity(ViewPager2 viewPager2) {
        try {
            Field recyclerViewField = ViewPager2.class.getDeclaredField("mRecyclerView");
            recyclerViewField.setAccessible(true);

            RecyclerView recyclerView = (RecyclerView) recyclerViewField.get(viewPager2);

            Field touchSlopField = RecyclerView.class.getDeclaredField("mTouchSlop");
            touchSlopField.setAccessible(true);

            Object touchSlopBox = touchSlopField.get(recyclerView);
            if (touchSlopBox != null) {
                int touchSlop = (int) touchSlopBox;
                touchSlopField.set(recyclerView, touchSlop * 4);
            }
        } catch (NoSuchFieldException | IllegalAccessException ignore) {}
    }

    /** Lets the user close this screen with a swipe to the right, unless they turned that off. */
    protected void enableSwipeRightToGoBack() {
        if (getDefaultSharedPreferences().getBoolean(SharedPreferencesUtils.SWIPE_RIGHT_TO_GO_BACK, true)) {
            sliderPanel = Slidr.attach(this);
        }
    }

    protected void setPages(@NonNull ViewPager2 pages) {
        this.pages = pages;
        pages.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                BaseActivity.this.onPageSelected(position);
            }
        });
        ((RecyclerView) pages.getChildAt(0)).addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
            @Override
            public void onChildViewAttachedToWindow(@NonNull View page) {
                if (page instanceof ViewGroup) {
                    renewLayoutRequests((ViewGroup) page);
                }
            }

            @Override
            public void onChildViewDetachedFromWindow(@NonNull View page) {
            }
        });
    }

    /**
     * Lets the views of a page that still wait for their layout ask for it again. Android only remembers them, but not their
     * parents, if the page leaves the screen during a layout and something else on it asks for one at that moment, as the
     * circle that shows the loading does. What has just been loaded would then stay invisible.
     */
    private static void renewLayoutRequests(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child.getVisibility() == View.GONE) {
                continue;
            }
            if (child.isLayoutRequested() && !parent.isLayoutRequested()) {
                child.requestLayout();
            }
            if (child instanceof ViewGroup) {
                renewLayoutRequests((ViewGroup) child);
            }
        }
    }

    protected void onPageSelected(int position) {
        // From the other pages, a swipe to the right leads to the page before.
        isOnFirstPage = position == 0;
        updateSwiping();
    }

    /** Keeps the screen and its pages where they are while the user swipes something on it sideways. */
    public void holdStill(boolean hold) {
        isHeldStill = hold;
        updateSwiping();
    }

    /** @param event what happens to a view that the user can swipe sideways */
    public void holdStillDuring(MotionEvent event) {
        int action = event.getActionMasked();
        holdStill(action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL);
    }

    private void updateSwiping() {
        if (sliderPanel != null) {
            if (isHeldStill || !isOnFirstPage) {
                sliderPanel.lock();
            } else {
                sliderPanel.unlock();
            }
        }
        if (pages != null) {
            pages.setUserInputEnabled(!isHeldStill && canSwipeBetweenPages());
        }
    }

    protected boolean canSwipeBetweenPages() {
        return !getDefaultSharedPreferences().getBoolean(SharedPreferencesUtils.DISABLE_SWIPING_BETWEEN_TABS, false);
    }

    /** The screen that shows a view with this context, if it is one of this kind. */
    @Nullable
    public static BaseActivity of(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof BaseActivity) {
                return (BaseActivity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    public void copyText(String text) {
        copyText(text, false);
    }

    /** @param isSecret whether nobody may see it when the system shows what has been copied */
    public void copyText(String text, boolean isSecret) {
        ClipData clip = ClipData.newPlainText(getString(R.string.application_name), text);
        if (isSecret && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
        }
        ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(clip);
        // From Android 13 the system says so itself.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, R.string.copy_success, Toast.LENGTH_SHORT).show();
        }
    }

    /** Lets the user choose an app that gets the text. */
    public void shareText(String text) {
        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        try {
            startActivity(Intent.createChooser(share, getString(R.string.share)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show();
        }
    }
}
