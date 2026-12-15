package eu.toldi.infinityforlemmy.customviews;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.core.view.MenuItemCompat;

import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.badge.BadgeUtils;
import com.google.android.material.bottomappbar.BottomAppBar;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.navigationrail.NavigationRailView;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils;

public class NavigationWrapper {
    public BottomAppBar bottomAppBar;
    public LinearLayout linearLayoutBottomAppBar;
    public ImageView option1BottomAppBar;
    public ImageView option2BottomAppBar;
    public ImageView option3BottomAppBar;
    public ImageView option4BottomAppBar;

    public NavigationRailView navigationRailView;
    public FloatingActionButton floatingActionButton;

    /** The option shown in each slot, as bound by {@link #bindOptions}. Main and other screens share the Inbox value. */
    private int[] options = new int[0];
    private int inboxCount;
    private BadgeDrawable badge;
    private View badgeAnchor;

    public NavigationWrapper(BottomAppBar bottomAppBar, LinearLayout linearLayoutBottomAppBar,
                             ImageView option1BottomAppBar, ImageView option2BottomAppBar,
                             ImageView option3BottomAppBar, ImageView option4BottomAppBar,
                             FloatingActionButton floatingActionButton, NavigationRailView navigationRailView,
                             boolean showBottomAppBar) {
        this.bottomAppBar = bottomAppBar;
        this.linearLayoutBottomAppBar = linearLayoutBottomAppBar;
        this.option1BottomAppBar = option1BottomAppBar;
        this.option2BottomAppBar = option2BottomAppBar;
        this.option3BottomAppBar = option3BottomAppBar;
        this.option4BottomAppBar = option4BottomAppBar;
        this.navigationRailView = navigationRailView;
        if (navigationRailView != null) {
            if (showBottomAppBar) {
                this.floatingActionButton = (FloatingActionButton) navigationRailView.getHeaderView();
            } else {
                navigationRailView.setVisibility(View.GONE);
                this.floatingActionButton = floatingActionButton;
            }
        } else {
            this.floatingActionButton = floatingActionButton;
        }
    }

    public void applyCustomTheme(int bottomAppBarIconColor, int bottomAppBarBackgroundColor) {
        if (navigationRailView == null) {
            option1BottomAppBar.setColorFilter(bottomAppBarIconColor, android.graphics.PorterDuff.Mode.SRC_IN);
            option2BottomAppBar.setColorFilter(bottomAppBarIconColor, android.graphics.PorterDuff.Mode.SRC_IN);
            option3BottomAppBar.setColorFilter(bottomAppBarIconColor, android.graphics.PorterDuff.Mode.SRC_IN);
            option4BottomAppBar.setColorFilter(bottomAppBarIconColor, android.graphics.PorterDuff.Mode.SRC_IN);
            bottomAppBar.setBackgroundTint(ColorStateList.valueOf(bottomAppBarBackgroundColor));
        } else {
            navigationRailView.setBackgroundColor(bottomAppBarBackgroundColor);
            applyMenuItemTheme(navigationRailView.getMenu(), bottomAppBarIconColor);
        }
    }

    @SuppressLint("RestrictedApi")
    private void applyMenuItemTheme(Menu menu, int bottomAppBarIconColor) {
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (((MenuItemImpl) item).requestsActionButton()) {
                MenuItemCompat.setIconTintList(item, ColorStateList.valueOf(bottomAppBarIconColor));
            }
        }
    }

    public void bindOptionDrawableResource(int... imageResources) {
        if (navigationRailView == null) {
            bottomAppBar.setVisibility(View.VISIBLE);
        } else {
            navigationRailView.setVisibility(View.VISIBLE);
        }

        if (imageResources.length == 2) {
            if (navigationRailView == null) {
                linearLayoutBottomAppBar.setWeightSum(3);
                option1BottomAppBar.setVisibility(View.GONE);
                option3BottomAppBar.setVisibility(View.GONE);

                option2BottomAppBar.setImageResource(imageResources[0]);
                option4BottomAppBar.setImageResource(imageResources[1]);
            } else {
                Menu menu = navigationRailView.getMenu();
                menu.findItem(R.id.navigation_rail_option_1).setIcon(imageResources[0]);
                menu.findItem(R.id.navigation_rail_option_2).setIcon(imageResources[1]);
                menu.findItem(R.id.navigation_rail_option_3).setVisible(false);
                menu.findItem(R.id.navigation_rail_option_4).setVisible(false);
            }
        } else {
            if (navigationRailView == null) {
                option1BottomAppBar.setImageResource(imageResources[0]);
                option2BottomAppBar.setImageResource(imageResources[1]);
                option3BottomAppBar.setImageResource(imageResources[2]);
                option4BottomAppBar.setImageResource(imageResources[3]);
            } else {
                Menu menu = navigationRailView.getMenu();
                menu.findItem(R.id.navigation_rail_option_1).setIcon(imageResources[0]);
                menu.findItem(R.id.navigation_rail_option_2).setIcon(imageResources[1]);
                menu.findItem(R.id.navigation_rail_option_3).setIcon(imageResources[2]);
                menu.findItem(R.id.navigation_rail_option_4).setIcon(imageResources[3]);
            }
        }
    }

    public void showNavigation() {
        if (bottomAppBar != null) {
            bottomAppBar.performShow();
        }
    }

    public void hideNavigation() {
        if (bottomAppBar != null) {
            bottomAppBar.performHide();
        }
    }

    public void showFab() {
        if (navigationRailView == null) {
            floatingActionButton.show();
        }
    }

    public void hideFab() {
        if (navigationRailView == null) {
            floatingActionButton.hide();
        }
    }

    /** Records which option each visible slot shows, in the order passed to {@link #bindOptionDrawableResource}. */
    public void bindOptions(int... options) {
        this.options = options.clone();
    }

    /**
     * Shows the unread inbox count on the Inbox option, if one is bound. A negative value is a change to the
     * current count, as sent when a single message is read.
     */
    @SuppressLint("UnsafeOptInUsageError")
    public void setInboxCount(Context context, int count, int backgroundColor, int textColor) {
        inboxCount = count < 0 ? Math.max(0, inboxCount + count) : count;
        int slot = -1;
        for (int i = 0; i < options.length; i++) {
            if (options[i] == SharedPreferencesUtils.MAIN_ACTIVITY_BOTTOM_APP_BAR_OPTION_INBOX) {
                slot = i;
                break;
            }
        }
        if (navigationRailView != null) {
            int[] items = {R.id.navigation_rail_option_1, R.id.navigation_rail_option_2,
                    R.id.navigation_rail_option_3, R.id.navigation_rail_option_4};
            for (int item : items) navigationRailView.removeBadge(item);
            if (slot >= 0 && inboxCount > 0) {
                BadgeDrawable railBadge = navigationRailView.getOrCreateBadge(items[slot]);
                railBadge.setNumber(inboxCount);
                railBadge.setBackgroundColor(backgroundColor);
                railBadge.setBadgeTextColor(textColor);
            }
            return;
        }
        if (badge != null && badgeAnchor != null) {
            BadgeUtils.detachBadgeDrawable(badge, badgeAnchor);
            badge = null;
            badgeAnchor = null;
        }
        if (slot < 0 || inboxCount <= 0) return;
        // With two options the bar shows only the second and fourth slots.
        ImageView[] anchors = options.length == 2
                ? new ImageView[]{option2BottomAppBar, option4BottomAppBar}
                : new ImageView[]{option1BottomAppBar, option2BottomAppBar, option3BottomAppBar, option4BottomAppBar};
        ImageView anchor = anchors[slot];
        BadgeDrawable drawable = BadgeDrawable.create(context);
        drawable.setNumber(inboxCount);
        drawable.setBackgroundColor(backgroundColor);
        drawable.setBadgeTextColor(textColor);
        badge = drawable;
        badgeAnchor = anchor;
        anchor.post(() -> {
            if (badge != drawable) return;
            drawable.setHorizontalOffset(anchor.getWidth() / 4);
            BadgeUtils.attachBadgeDrawable(drawable, anchor);
        });
    }

    public int getInboxCount() {
        return inboxCount;
    }
}
