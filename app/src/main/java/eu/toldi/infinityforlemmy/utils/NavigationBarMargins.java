package eu.toldi.infinityforlemmy.utils;

import android.view.View;
import android.view.ViewGroup;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Keeps a media viewer's video controls clear of the navigation bar and display cutouts, at the bottom and on either
 * side in landscape.
 *
 * <p>The insets are read from the window rather than dispatched: pages of a gallery are added after the first layout,
 * and the views above them only pass insets on when they change, so a page could miss them. The stable navigation
 * bar inset is used, so the controls keep their place while the viewer hides the bars.
 */
public final class NavigationBarMargins {
    private NavigationBarMargins() {
    }

    public static void apply(View view) {
        Runnable update = () -> {
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(view);
            if (insets == null || !(view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
                return;
            }
            Insets bars = Insets.max(
                    insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars()),
                    insets.getInsets(WindowInsetsCompat.Type.displayCutout()));
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            if (params.bottomMargin != bars.bottom || params.leftMargin != bars.left || params.rightMargin != bars.right) {
                params.bottomMargin = bars.bottom;
                params.leftMargin = bars.left;
                params.rightMargin = bars.right;
                view.setLayoutParams(params);
            }
        };
        // Rotation and multi-window change the insets. The margins only change when they differ, and after the layout
        // pass that reported it, not within it.
        view.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> v.post(update));
        view.post(update);
    }
}
