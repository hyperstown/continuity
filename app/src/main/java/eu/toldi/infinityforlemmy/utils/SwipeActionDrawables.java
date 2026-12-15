package eu.toldi.infinityforlemmy.utils;

import android.content.res.Resources;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;

import androidx.core.content.res.ResourcesCompat;

import eu.toldi.infinityforlemmy.R;
import eu.toldi.infinityforlemmy.customtheme.CustomThemeWrapper;

/** The background and icon shown behind a post or comment while it is swiped for an action. */
public final class SwipeActionDrawables {
    private SwipeActionDrawables() {}

    public static ColorDrawable background(CustomThemeWrapper theme, int action) {
        switch (action) {
            case SharedPreferencesUtils.SWIPE_ACITON_UPVOTE:
                return new ColorDrawable(theme.getUpvoted());
            case SharedPreferencesUtils.SWIPE_ACITON_DOWNVOTE:
                return new ColorDrawable(theme.getDownvoted());
            default:
                return new ColorDrawable(theme.getColorAccent());
        }
    }

    /** @param post whether the swiped item is a post in a feed; Hide collapses a comment instead. */
    public static Drawable icon(Resources resources, int action, boolean post) {
        int icon;
        switch (action) {
            case SharedPreferencesUtils.SWIPE_ACITON_UPVOTE:
                icon = R.drawable.ic_arrow_upward_black_24dp;
                break;
            case SharedPreferencesUtils.SWIPE_ACITON_DOWNVOTE:
                icon = R.drawable.ic_arrow_downward_black_24dp;
                break;
            default:
                icon = post ? R.drawable.ic_hide_read_posts_24dp : R.drawable.ic_expand_less_grey_24dp;
                break;
        }
        return ResourcesCompat.getDrawable(resources, icon, null);
    }
}
